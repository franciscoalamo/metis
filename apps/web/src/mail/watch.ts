import "server-only";
import { getWorkspaceMailboxByLinkId, resolveConnectionAuth } from "@/connections";
import { sanitizeError } from "@/lib/errors/sanitize-error";
import type { MailChangeEvent } from "@/server/schema";

import { getMailAdapter, type MailAdapter } from "./adapter";
import type { MailSession } from "./session";

const CURSOR_POLL_MS = 15_000;
const LISTING_POLL_MS = 60_000;
const RETRY_MIN_MS = 5_000;
const RETRY_MAX_MS = 5 * 60_000;
const STABLE_WATCH_MS = 60_000;
const ARM_TIMEOUT_MS = 10_000;
const COALESCE_MS = 1_000;
const STREAM_MS = 30 * 60_000;
const MAX_STREAMS_PER_USER = 8;
const MAX_MAILBOXES_PER_STREAM = 25;

interface WatchTarget {
  linkId: string;
  mailboxId: string;
  workspaceId: string;
}

interface Watch {
  listeners: Set<() => void>;
  controller: AbortController;
  armed: Promise<void>;
}

interface PollState {
  cursor: string | null;
  head: string | null;
  listing: boolean;
}

const watches = new Map<string, Watch>();
const streams = new Map<string, AbortController[]>();

function sleep(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve) => {
    if (signal.aborted) {
      resolve();
      return;
    }
    const done = () => {
      clearTimeout(timer);
      signal.removeEventListener("abort", done);
      resolve();
    };
    const timer = setTimeout(done, ms);
    timer.unref?.();
    signal.addEventListener("abort", done, { once: true });
  });
}

async function adapterFor(target: WatchTarget): Promise<MailAdapter> {
  const found = await getWorkspaceMailboxByLinkId(target.linkId, target.workspaceId);
  if (!found || found.id !== target.mailboxId) {
    throw new Error("That mailbox is no longer in the workspace");
  }
  const auth = await resolveConnectionAuth(found);
  if (!auth) throw new Error(`Could not authenticate ${found.email}`);
  return getMailAdapter(found.provider, auth, found.id);
}

async function poll(adapter: MailAdapter, state: PollState, notify: () => void): Promise<number> {
  if (adapter.changes && !state.listing) {
    const changed = await adapter.changes("inbox", state.cursor);
    if (changed?.expired) {
      state.cursor = null;
      notify();
      return RETRY_MIN_MS;
    }
    if (changed) {
      if (state.cursor && changed.ids.length > 0) notify();
      state.cursor = changed.cursor || null;
      return CURSOR_POLL_MS;
    }
    state.listing = true;
  }
  const listed = await adapter.listMessages("inbox", undefined, 1);
  const head = listed.emails?.[0]?.id ?? "";
  if (state.head !== null && head !== state.head) notify();
  state.head = head;
  return LISTING_POLL_MS;
}

async function run(
  target: WatchTarget,
  signal: AbortSignal,
  notify: () => void,
  arm: () => void,
): Promise<void> {
  const state: PollState = { cursor: null, head: null, listing: false };
  let armed = false;
  let failures = 0;
  const ready = () => {
    if (armed) notify();
    armed = true;
    arm();
  };

  /* oxlint-disable eslint/no-await-in-loop -- one watch round at a time, until the last subscriber leaves */
  while (!signal.aborted) {
    let wait = RETRY_MIN_MS;
    let reached = false;
    const started = Date.now();
    try {
      const adapter = await adapterFor(target);
      if (adapter.watch) {
        await adapter.watch("inbox", {
          signal,
          onChange: notify,
          onReady: () => {
            reached = true;
            ready();
          },
        });
        if (signal.aborted) return;
        if (!reached || Date.now() - started < STABLE_WATCH_MS) {
          throw new Error("The mail server closed the connection");
        }
      } else {
        wait = await poll(adapter, state, notify);
        if (!armed) ready();
      }
      failures = 0;
    } catch (err) {
      if (signal.aborted) return;
      failures = reached && Date.now() - started >= STABLE_WATCH_MS ? 1 : failures + 1;
      wait = Math.min(RETRY_MAX_MS, RETRY_MIN_MS * 2 ** (failures - 1));
      console.warn(`[mail] watching mailbox ${target.mailboxId} failed: ${sanitizeError(err)}`);
    }
    await sleep(wait, signal);
  }
  /* oxlint-enable eslint/no-await-in-loop */
}

function subscribe(target: WatchTarget, onChange: () => void) {
  let watch = watches.get(target.linkId);
  if (!watch) {
    const controller = new AbortController();
    const listeners = new Set<() => void>();
    const notify = () => {
      for (const listener of listeners) listener();
    };
    const armed = new Promise<void>((resolve) => {
      void run(target, controller.signal, notify, resolve);
    });
    watch = { listeners, controller, armed };
    watches.set(target.linkId, watch);
  }
  const current = watch;
  current.listeners.add(onChange);
  return {
    armed: current.armed,
    stop() {
      current.listeners.delete(onChange);
      if (current.listeners.size > 0) return;
      current.controller.abort();
      if (watches.get(target.linkId) === current) watches.delete(target.linkId);
    },
  };
}

function admit(userId: string, controller: AbortController): () => void {
  const open = streams.get(userId) ?? [];
  open.push(controller);
  streams.set(userId, open);
  while (open.length > MAX_STREAMS_PER_USER) open.shift()?.abort();
  return () => {
    const index = open.indexOf(controller);
    if (index !== -1) open.splice(index, 1);
    if (open.length === 0 && streams.get(userId) === open) streams.delete(userId);
  };
}

export async function* watchMailChanges(
  mail: Pick<MailSession, "userId" | "workspaceId" | "mailboxes">,
  signal?: AbortSignal,
): AsyncGenerator<MailChangeEvent, void, void> {
  if (signal?.aborted) return;
  const controller = new AbortController();
  const abort = () => controller.abort();
  signal?.addEventListener("abort", abort, { once: true });
  const release = admit(mail.userId, controller);
  const timer = setTimeout(abort, STREAM_MS);
  timer.unref?.();

  let pending = false;
  let wake: (() => void) | null = null;
  const notify = () => {
    pending = true;
    wake?.();
  };
  controller.signal.addEventListener("abort", () => wake?.(), { once: true });

  const subscriptions = mail.mailboxes.slice(0, MAX_MAILBOXES_PER_STREAM).map((mailbox) =>
    subscribe(
      {
        linkId: mailbox.linkId,
        mailboxId: mailbox.mailboxId,
        workspaceId: mail.workspaceId,
      },
      notify,
    ),
  );

  try {
    await Promise.race([
      Promise.all(subscriptions.map((subscription) => subscription.armed)),
      sleep(ARM_TIMEOUT_MS, controller.signal),
    ]);
    if (controller.signal.aborted) return;
    pending = false;
    yield { kind: "ready" };

    /* oxlint-disable eslint/no-await-in-loop -- the stream waits for one change at a time */
    while (!controller.signal.aborted) {
      if (!pending) {
        await new Promise<void>((resolve) => {
          wake = resolve;
        });
        wake = null;
      }
      await sleep(COALESCE_MS, controller.signal);
      if (controller.signal.aborted) return;
      pending = false;
      yield { kind: "changed" };
    }
    /* oxlint-enable eslint/no-await-in-loop */
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener("abort", abort);
    for (const subscription of subscriptions) subscription.stop();
    release();
  }
}

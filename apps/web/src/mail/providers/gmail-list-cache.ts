import type { gmail_v1 } from "@googleapis/gmail";

import type { Email } from "@/types/mail";

import { gmailCall } from "./gmail-throttle";

export type CachedEmail = Omit<Email, "isRead" | "isStarred" | "labels" | "folder">;

interface Entry {
  email: CachedEmail;
  labels: string[];
}

interface State {
  historyId: string;
  entries: Map<string, Entry>;
}

const MAX_MAILBOXES = 50;
const MAX_ENTRIES = 1000;
const HISTORY_PAGES = 5;

const states = new Map<string, State>();

export interface ListCache {
  get(id: string): Entry | undefined;
  put(id: string, email: CachedEmail, labels: string[]): void;
  history: "fresh" | "synced" | "reset";
}

function remember(key: string, state: State): void {
  states.delete(key);
  states.set(key, state);
  while (states.size > MAX_MAILBOXES) {
    const oldest = states.keys().next().value;
    if (oldest === undefined) break;
    states.delete(oldest);
  }
}

async function start(gmail: gmail_v1.Gmail, accessToken: string): Promise<State> {
  const profile = await gmailCall(accessToken, () => gmail.users.getProfile({ userId: "me" }));
  return { historyId: profile.data.historyId ?? "", entries: new Map() };
}

async function sync(state: State, gmail: gmail_v1.Gmail, accessToken: string): Promise<boolean> {
  let pageToken: string | undefined;
  let latest = state.historyId;
  for (let page = 0; page < HISTORY_PAGES; page += 1) {
    // oxlint-disable-next-line eslint/no-await-in-loop -- each history page needs the previous page's token
    const res = await gmailCall(accessToken, () =>
      gmail.users.history.list({
        userId: "me",
        startHistoryId: state.historyId,
        maxResults: 500,
        pageToken,
      }),
    );
    for (const record of res.data.history ?? []) {
      for (const deleted of record.messagesDeleted ?? []) {
        if (deleted.message?.id) state.entries.delete(deleted.message.id);
      }
      for (const change of record.labelsAdded ?? []) {
        const entry = change.message?.id ? state.entries.get(change.message.id) : undefined;
        if (entry) {
          entry.labels = [...new Set([...entry.labels, ...(change.labelIds ?? [])])];
        }
      }
      for (const change of record.labelsRemoved ?? []) {
        const entry = change.message?.id ? state.entries.get(change.message.id) : undefined;
        if (entry) {
          const removed = new Set(change.labelIds ?? []);
          entry.labels = entry.labels.filter((label) => !removed.has(label));
        }
      }
    }
    latest = res.data.historyId ?? latest;
    pageToken = res.data.nextPageToken ?? undefined;
    if (!pageToken) {
      state.historyId = latest;
      return true;
    }
  }
  return false;
}

export async function gmailListCache(
  key: string,
  gmail: gmail_v1.Gmail,
  accessToken: string,
): Promise<ListCache | null> {
  let state = states.get(key);
  let history: ListCache["history"] = "synced";
  if (state) {
    const current = state;
    const ok = await sync(current, gmail, accessToken).catch(() => false);
    if (!ok) state = undefined;
    if (!ok) history = "reset";
  } else {
    history = "fresh";
  }
  state ??= await start(gmail, accessToken).catch((err: unknown) => {
    console.warn("[gmail] list cache unavailable, reading every message:", err);
    return undefined;
  });
  if (!state) {
    states.delete(key);
    return null;
  }
  remember(key, state);
  const { entries } = state;
  return {
    history,
    get: (id) => entries.get(id),
    put(id, email, labels) {
      entries.delete(id);
      entries.set(id, { email, labels });
      while (entries.size > MAX_ENTRIES) {
        const oldest = entries.keys().next().value;
        if (oldest === undefined) break;
        entries.delete(oldest);
      }
    },
  };
}

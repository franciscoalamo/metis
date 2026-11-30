import { env } from "@metis/e2e/lib/env";
import { ImapFlow } from "imapflow";
import { expect, test } from "vitest";

import { APP } from "../../clients/harness";
import { signIn } from "../../clients/sign-in";
import { uniqueName } from "../support/poll";
import { ana, mailboxScope, totpCode } from "../support/session";

const EVENT_TIMEOUT = 30_000;
const STREAM_LIMIT = 8;

async function withImap<T>(run: (client: ImapFlow) => Promise<T>): Promise<T> {
  const client = new ImapFlow({
    host: env.imap.host,
    port: env.imap.port,
    secure: false,
    auth: { user: env.imap.user, pass: env.imap.pass },
    logger: false,
  });
  await client.connect();
  try {
    return await run(client);
  } finally {
    await client.logout();
  }
}

async function removeFromInbox(subject: string): Promise<void> {
  await withImap(async (client) => {
    const lock = await client.getMailboxLock("INBOX");
    try {
      const found = await client.search({ subject }, { uid: true });
      if (found && found.length > 0) await client.messageDelete(found, { uid: true });
    } finally {
      lock.release();
    }
  });
}

interface ChangeStream {
  status: number;
  contentType: string;
  buffering: string;
  next(): Promise<string>;
  close(): Promise<void>;
}

async function watch(cookie: string, scope: object): Promise<ChangeStream> {
  const controller = new AbortController();
  const res = await fetch(`${APP}/rpc/mail/changes/watch`, {
    method: "POST",
    headers: { "content-type": "application/json", origin: APP, cookie },
    body: JSON.stringify({ json: scope }),
    signal: controller.signal,
  });
  const reader = res.body?.getReader();
  const decoder = new TextDecoder();
  let buffered = "";

  const read = async (): Promise<string> => {
    for (;;) {
      const end = buffered.indexOf("\n\n");
      if (end !== -1) {
        const block = buffered.slice(0, end);
        buffered = buffered.slice(end + 2);
        const event = /^event: (.*)$/m.exec(block)?.[1] ?? "";
        const data = /^data: (.*)$/m.exec(block)?.[1] ?? "";
        if (event === "done") return "done";
        if (event !== "message") continue;
        const parsed: unknown = JSON.parse(data);
        const kind =
          parsed && typeof parsed === "object" && "json" in parsed ? parsed.json : undefined;
        if (kind && typeof kind === "object" && "kind" in kind) return String(kind.kind);
        continue;
      }
      if (!reader) return "done";
      const chunk = await reader.read();
      if (chunk.done) return "done";
      buffered += decoder.decode(chunk.value, { stream: true });
    }
  };

  return {
    status: res.status,
    contentType: res.headers.get("content-type") ?? "",
    buffering: res.headers.get("x-accel-buffering") ?? "",
    next: () =>
      Promise.race([
        read(),
        new Promise<string>((resolve) => setTimeout(() => resolve("timeout"), EVENT_TIMEOUT)),
      ]),
    close: async () => {
      controller.abort();
      await reader?.cancel().catch(() => undefined);
    },
  };
}

test("the mailbox change stream reports mail the moment it arrives and leaves", async () => {
  const { cookie, account } = await ana();
  const subject = uniqueName();
  const stream = await watch(cookie, mailboxScope(account));
  try {
    expect(stream.status).toBe(200);
    expect(stream.contentType).toContain("text/event-stream");
    expect(stream.buffering).toBe("no");
    expect(await stream.next()).toBe("ready");

    const sentAt = Date.now();
    await withImap((client) =>
      client.append(
        "INBOX",
        `From: widget@demo.trymetis.email\r\nTo: ${env.imap.user}\r\nSubject: ${subject}\r\nDate: ${new Date().toUTCString()}\r\n\r\nA message for the change stream.\r\n`,
        ["\\Seen"],
      ),
    );
    expect(await stream.next()).toBe("changed");
    expect(Date.now() - sentAt).toBeLessThan(10_000);

    await removeFromInbox(subject);
    expect(await stream.next()).toBe("changed");
  } finally {
    await stream.close();
    await removeFromInbox(subject);
  }
});

test("the All mailboxes change stream reports new mail too", async () => {
  const { cookie, account } = await ana();
  const subject = uniqueName();
  const stream = await watch(cookie, { workspaceSlug: account.workspaceSlug, mailboxSlug: "all" });
  try {
    expect(await stream.next()).toBe("ready");
    await withImap((client) =>
      client.append(
        "INBOX",
        `From: widget@demo.trymetis.email\r\nTo: ${env.imap.user}\r\nSubject: ${subject}\r\nDate: ${new Date().toUTCString()}\r\n\r\nA message for the change stream.\r\n`,
        ["\\Seen"],
      ),
    );
    expect(await stream.next()).toBe("changed");
  } finally {
    await stream.close();
    await removeFromInbox(subject);
  }
});

test("the mailbox change stream is closed to anyone outside the workspace", async () => {
  const { account } = await ana();
  const anonymous = await watch("", mailboxScope(account));
  await anonymous.close();
  expect(anonymous.status).toBe(401);

  const member = await signIn(account.member.email, account.member.password, () =>
    totpCode(account.member.totpURI),
  );
  const outsider = await watch(member, mailboxScope(account));
  await outsider.close();
  expect(outsider.status).toBe(403);
});

test("opening more change streams than one person may hold closes the oldest", async () => {
  const { cookie, account } = await ana();
  const streams: ChangeStream[] = [];
  try {
    for (let index = 0; index <= STREAM_LIMIT; index += 1) {
      const stream = await watch(cookie, mailboxScope(account));
      expect(await stream.next()).toBe("ready");
      streams.push(stream);
    }
    expect(await streams[0]?.next()).toBe("done");
  } finally {
    await Promise.all(streams.map((stream) => stream.close()));
  }
});

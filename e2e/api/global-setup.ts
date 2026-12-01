import { type Account, harness } from "../clients/harness";
import { assertNoLlmMisses } from "../clients/llm-misses";
import { type Rpc, rpcWithCookie } from "../clients/rpc";
import { signIn } from "../clients/sign-in";
import { INBOX_PAGE_SIZE } from "../lib/llm-scenarios";
import { mailboxScope, saveSession } from "./support/session";

export async function setup() {
  const account = await harness.account();
  const cookie = await signIn(account.email, account.password, () => harness.totp());
  await saveSession(cookie);

  const rpc = rpcWithCookie(cookie);
  const { emails } = await rpc<{ emails: { id: string; isRead: boolean }[] }>(
    "mail.messages.list",
    { ...mailboxScope(account), folder: "inbox", limit: INBOX_PAGE_SIZE },
  );
  const unread = emails.filter((e) => !e.isRead).map((e) => e.id);
  if (unread.length > 0) {
    await rpc("mail.messages.markRead", {
      ...mailboxScope(account),
      ids: unread,
      read: true,
    });
  }
  await classifyFirstPage(rpc, account);
}

async function classifyFirstPage(rpc: Rpc, account: Account) {
  const scope = mailboxScope(account);
  const { emails } = await rpc<{ emails: ListedEmail[] }>("mail.messages.list", {
    ...scope,
    folder: "inbox",
    limit: INBOX_PAGE_SIZE,
  });
  const attempted = new Set<string>();
  for (;;) {
    const { labels } = await rpc<{ labels: Record<string, unknown> }>("mail.labels.getMap", scope);
    const batch = emails.filter((e) => !labels[e.id] && !attempted.has(e.id)).slice(0, 25);
    if (batch.length === 0) return;
    for (const e of batch) attempted.add(e.id);
    await rpc("mail.labels.classify", {
      ...scope,
      items: batch.map((e) => ({
        id: e.id,
        sender: e.fromName || e.from,
        subject: e.subject,
        snippet: e.snippet,
      })),
    });
  }
}

type ListedEmail = {
  id: string;
  from: string;
  fromName?: string;
  subject: string;
  snippet: string;
};

export async function teardown() {
  await assertNoLlmMisses();
}

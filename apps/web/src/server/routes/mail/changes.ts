import "server-only";
import { eventIterator } from "@orpc/server";

import { watchMailChanges } from "@/mail/watch";
import { mailSession } from "@/server/middlewares/mail-session";
import { mailboxScopeSchema, mailChangeEventSchema } from "@/server/schema";

export const changesRouter = {
  watch: mailSession(mailboxScopeSchema)
    .output(eventIterator(mailChangeEventSchema))
    .handler(async function* watch({ context, signal }) {
      yield* watchMailChanges(context.mail, signal);
    }),
};

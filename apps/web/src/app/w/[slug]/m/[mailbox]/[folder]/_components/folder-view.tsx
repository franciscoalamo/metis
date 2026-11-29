"use client";

import { skipToken, useQuery } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { useEffect, useEffectEvent } from "react";
import { toast } from "sonner";

import { useIsMobile } from "@/hooks/use-is-mobile";
import { useMailboxScope } from "@/hooks/use-workspace-path";
import { orpc, rpc } from "@/lib/orpc";
import { listenPendingOpen, takePendingOpen } from "@/mail/pending-open";
import { type MailListView, useMailStore } from "@/store/mail-store";
import type { Email, MailFolder } from "@/types/mail";

import { EmailDetail } from "./email-detail";
import { EmailList } from "./email-list";
import { ResizablePanels } from "./resizable-panels";

interface FolderViewProps {
  folder: MailFolder;
  view?: MailListView;
}

export function FolderView({ folder, view = "folder" }: FolderViewProps) {
  const scope = useMailboxScope();
  const { selectedEmail, setSelectedFolder, setSelectedEmail } = useMailStore();
  const isMobile = useIsMobile();
  const searchParams = useSearchParams();
  const messageId = searchParams.get("message");
  const threadId = searchParams.get("thread");
  const linkedThread = useQuery(
    rpc.mail.thread.get.queryOptions({
      input: messageId && threadId ? { ...scope, threadId } : skipToken,
    }),
  );

  const open = useEffectEvent((pending: Email) => {
    setSelectedEmail({ ...pending, isRead: true });
    if (!pending.isRead) {
      orpc.mail.messages.markRead({ ...scope, ids: [pending.id], read: true }).catch(() => {});
    }
  });

  useEffect(() => {
    setSelectedFolder(folder, view);
    const pending = takePendingOpen();
    if (pending && pending.folder === folder) open(pending);
    return listenPendingOpen((email) => {
      if (email.folder !== folder) return false;
      if (email.mailboxSlug && email.mailboxSlug !== scope.mailboxSlug) {
        return false;
      }
      open(email);
      return true;
    });
  }, [folder, view, setSelectedFolder, scope]);

  useEffect(() => {
    if (!messageId || !threadId || (!linkedThread.data && !linkedThread.error)) return;
    const url = new URL(window.location.href);
    if (
      url.searchParams.get("message") !== messageId ||
      url.searchParams.get("thread") !== threadId
    )
      return;
    url.searchParams.delete("message");
    url.searchParams.delete("thread");
    window.history.replaceState(null, "", `${url.pathname}${url.search}${url.hash}`);
    const email = linkedThread.data?.messages.find(
      (message) => message.id === messageId && message.folder === folder,
    );
    if (email) open(email);
    else {
      toast.error(
        linkedThread.error
          ? "Couldn't open this message. Try again."
          : "This message is no longer available in this folder.",
      );
    }
  }, [messageId, threadId, linkedThread.data, linkedThread.error, folder]);

  if (!selectedEmail) {
    return (
      <div className="flex h-full flex-1 flex-col overflow-hidden">
        <EmailList folder={folder} view={view} />
      </div>
    );
  }

  if (isMobile) {
    return (
      <div className="flex h-full min-w-0 flex-1 flex-col overflow-hidden">
        <EmailDetail />
      </div>
    );
  }

  return (
    <ResizablePanels defaultLeftWidth={340} minLeftWidth={280} maxLeftWidth={520}>
      <EmailList folder={folder} view={view} />
      <EmailDetail />
    </ResizablePanels>
  );
}

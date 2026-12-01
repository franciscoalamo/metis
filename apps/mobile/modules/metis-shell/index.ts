import { type EventSubscription, NativeModule, requireNativeModule } from "expo";
import { Platform } from "react-native";

export interface UpdateProgress {
  downloaded: number;
  total: number;
}

declare class MetisShellModule extends NativeModule<{
  onUpdateProgress: (progress: UpdateProgress) => void;
}> {
  clearStorageData(): Promise<void>;
  clearCache(): Promise<void>;
  rememberWidgetMailbox(server: string, workspaceSlug: string, mailboxSlug: string): void;
  clearInboxWidgets(): void;
  refreshInboxWidgets(): void;
  setMailNotifications(enabled: boolean): void;
  installUpdate(url: string, sha256: string, version: string): Promise<"installing" | "permission">;
  setUpdateChecks(repo: string | null, enabled: boolean): void;
  markUpdateAnnounced(version: string): void;
}

const MetisShell = requireNativeModule<MetisShellModule>("MetisShell");

export function clearStorageData(): Promise<void> {
  return MetisShell.clearStorageData();
}

export function clearCache(): Promise<void> {
  return MetisShell.clearCache();
}

export function rememberWidgetMailbox(scope: {
  server: string;
  workspaceSlug: string;
  mailboxSlug: string;
}): void {
  if (Platform.OS === "android") {
    MetisShell.rememberWidgetMailbox(scope.server, scope.workspaceSlug, scope.mailboxSlug);
  }
}

export function clearInboxWidgets(): void {
  if (Platform.OS === "android") MetisShell.clearInboxWidgets();
}

export function refreshInboxWidgets(): void {
  if (Platform.OS === "android") MetisShell.refreshInboxWidgets();
}

export function installUpdate(
  url: string,
  sha256: string,
  version: string,
): Promise<"installing" | "permission"> {
  return MetisShell.installUpdate(url, sha256, version);
}

export function addUpdateProgressListener(
  listener: (progress: UpdateProgress) => void,
): EventSubscription {
  return MetisShell.addListener("onUpdateProgress", listener);
}

export function setUpdateChecks(repo: string | null, enabled: boolean): void {
  if (Platform.OS === "android") MetisShell.setUpdateChecks(repo, enabled);
}

export function markUpdateAnnounced(version: string): void {
  if (Platform.OS === "android") MetisShell.markUpdateAnnounced(version);
}

export function setMailNotifications(enabled: boolean): void {
  if (Platform.OS === "android") MetisShell.setMailNotifications(enabled);
}

import { NativeModule, requireNativeModule } from "expo";
import { Platform } from "react-native";

declare class MetisShellModule extends NativeModule {
  clearStorageData(): Promise<void>;
  clearCache(): Promise<void>;
  rememberWidgetMailbox(server: string, workspaceSlug: string, mailboxSlug: string): void;
  clearInboxWidgets(): void;
  refreshInboxWidgets(): void;
  setMailNotifications(enabled: boolean): void;
  installUpdate(url: string, sha256: string): Promise<"installing" | "permission">;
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

export function installUpdate(url: string, sha256: string): Promise<"installing" | "permission"> {
  return MetisShell.installUpdate(url, sha256);
}

export function setMailNotifications(enabled: boolean): void {
  if (Platform.OS === "android") MetisShell.setMailNotifications(enabled);
}

export interface Settings {
  restoreLastPage: boolean;
  textZoom: number;
  checkForUpdates: boolean;
  announcedVersion: string | null;
  mailNotifications: boolean;
}

export type OfflineReason = "offline" | "unreachable";

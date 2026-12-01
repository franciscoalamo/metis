import {
  ANDROID_APK,
  type ApkRelease,
  fetchGithubApkRelease,
  fetchLatestVersion,
  githubRepoSchema,
  isNewerVersion,
  latestFileUrl,
  type UpdateStatus,
} from "@metis/shell-core/update";
import { nativeApplicationVersion } from "expo-application";
import Constants from "expo-constants";
import { router } from "expo-router";
import { Alert, Linking, Platform } from "react-native";
import { create } from "zustand";

import {
  addUpdateProgressListener,
  installUpdate,
  markUpdateAnnounced,
  setUpdateChecks,
  type UpdateProgress,
} from "@/modules/metis-shell";

import { log } from "./log";
import { readSettings } from "./settings";
import { updateSettings } from "./shell";

const CHECK_INTERVAL_MS = 60 * 60 * 1000;

const configuredRepo = githubRepoSchema.safeParse(Constants.expoConfig?.extra?.updateRepo);
const githubRepo = configuredRepo.success ? configuredRepo.data : null;

export const updateSource = githubRepo ? `github.com/${githubRepo}` : "downloads.trymetis.email";
export const installsInApp = githubRepo !== null;

export const useUpdate = create<{
  status: UpdateStatus;
  installing: boolean;
  progress: UpdateProgress | null;
}>(() => ({
  status: { state: "idle" },
  installing: false,
  progress: null,
}));

let running: Promise<UpdateStatus> | null = null;
let lastAttempt = 0;
let latestApk: ApkRelease | null = null;
let openedFromNotification = false;

export const updatesSupported = Platform.OS === "android";

async function latestVersion(): Promise<string | null> {
  if (!githubRepo) return fetchLatestVersion("mobile");
  latestApk = await fetchGithubApkRelease(githubRepo);
  return latestApk?.version ?? null;
}

async function installLatest(apk: ApkRelease): Promise<void> {
  if (useUpdate.getState().installing) return;
  useUpdate.setState({ installing: true, progress: null });
  log("update install started", { version: apk.version });
  const subscription = addUpdateProgressListener((progress) => useUpdate.setState({ progress }));
  try {
    const result = await installUpdate(apk.url, apk.sha256, apk.version);
    if (result === "permission") {
      Alert.alert(
        "Allow installing updates",
        "Turn on “Allow from this source” for Metis Suite in the screen that opened, then tap Update again.",
      );
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    log("update install failed", { message });
    Alert.alert("Could not download the update", message);
  } finally {
    subscription.remove();
    useUpdate.setState({ installing: false, progress: null });
  }
}

export function downloadUpdate(): void {
  if (githubRepo) {
    if (latestApk) void installLatest(latestApk);
    return;
  }
  const url = latestFileUrl("mobile", ANDROID_APK);
  log("update download opened", { url });
  void Linking.openURL(url);
}

export function checkForUpdates(): Promise<UpdateStatus> {
  running ??= (async () => {
    lastAttempt = Date.now();
    useUpdate.setState({ status: { state: "checking" } });
    let status: UpdateStatus;
    try {
      const latest = await latestVersion();
      const current = nativeApplicationVersion ?? "";
      const checkedAt = Date.now();
      status =
        latest && isNewerVersion(latest, current)
          ? { state: "available", version: latest, checkedAt }
          : { state: "current", checkedAt };
      log("update check", { latest, current, source: updateSource });
    } catch (error) {
      status = { state: "failed", checkedAt: Date.now() };
      log("update check failed", {
        message: error instanceof Error ? error.message : String(error),
      });
    }
    useUpdate.setState({ status });
    return status;
  })().finally(() => {
    running = null;
  });
  return running;
}

export function markAnnounced(status: UpdateStatus): void {
  if (status.state !== "available") return;
  markUpdateAnnounced(status.version);
  if (readSettings().announcedVersion === status.version) return;
  updateSettings({ announcedVersion: status.version });
}

export function syncUpdateChecks(): void {
  setUpdateChecks(githubRepo, updatesSupported && readSettings().checkForUpdates);
}

export async function openUpdateFromNotification(): Promise<void> {
  if (!updatesSupported) return;
  openedFromNotification = true;
  log("update notification opened");
  router.push("/settings");
  const status = await checkForUpdates();
  markAnnounced(status);
  if (status.state === "available") downloadUpdate();
}

function announce(status: UpdateStatus): void {
  if (status.state !== "available" || openedFromNotification) return;
  if (readSettings().announcedVersion === status.version) return;
  markAnnounced(status);
  log("update announced", { version: status.version });
  Alert.alert(
    `Metis Suite ${status.version} is available`,
    githubRepo
      ? `A new version, v${status.version}, has been released. Do you want to update now?`
      : "Download the new version to install it over this one.",
    [
      { text: "Later", style: "cancel" },
      { text: githubRepo ? "Update" : "Download", onPress: downloadUpdate },
    ],
  );
}

export async function checkForUpdatesIfDue(trigger: "start" | "resume"): Promise<void> {
  if (!updatesSupported || !readSettings().checkForUpdates) return;
  if (trigger === "resume" && Date.now() - lastAttempt < CHECK_INTERVAL_MS) return;
  announce(await checkForUpdates());
}

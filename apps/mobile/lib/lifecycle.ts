import { parseDeepLink } from "@metis/shell-core/links";
import { addEventListener } from "@react-native-community/netinfo";
import { AppState, Linking } from "react-native";

import { refreshInboxWidgets, setMailNotifications } from "@/modules/metis-shell";

import { log } from "./log";
import { readSettings } from "./settings";
import { handleLink, reconnectOrRefresh, reopenServerPage, route, setNetworkOnline } from "./shell";
import { checkForUpdatesIfDue, openUpdateFromNotification, syncUpdateChecks } from "./update";

const WIDGET_REFRESH_DELAY_MS = 5000;

let started = false;

function isUpdateLink(link: string | null | undefined): boolean {
  if (!link || parseDeepLink(link)?.kind !== "update") return false;
  void openUpdateFromNotification();
  return true;
}

export function startShell() {
  if (started) {
    void Linking.getInitialURL().then((link) => {
      log("app reopened", { launchedWithLink: Boolean(link) });
      if (isUpdateLink(link)) return;
      if (link) void handleLink(link, "reopen");
      else reopenServerPage();
    });
    return;
  }
  started = true;
  setMailNotifications(readSettings().mailNotifications);
  syncUpdateChecks();

  addEventListener((state) => {
    setNetworkOnline(state.isConnected !== false);
  });

  let appState = AppState.currentState;
  AppState.addEventListener("change", (next) => {
    const resumed = appState !== "active" && next === "active";
    appState = next;
    if (!resumed) return;
    log("app resumed");
    setTimeout(refreshInboxWidgets, WIDGET_REFRESH_DELAY_MS);
    void reconnectOrRefresh("resume");
    void checkForUpdatesIfDue("resume");
  });

  Linking.addEventListener("url", ({ url }) => {
    if (!isUpdateLink(url)) void handleLink(url, "open-url");
  });

  void Linking.getInitialURL().then(async (link) => {
    log("app started", { launchedWithLink: Boolean(link) });
    const update = isUpdateLink(link);
    if (!link || update || !(await handleLink(link, "launch"))) await route();
    if (!update) void checkForUpdatesIfDue("start");
  });
}

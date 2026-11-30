import { addEventListener } from "@react-native-community/netinfo";
import { AppState, Linking } from "react-native";

import { refreshInboxWidgets, setMailNotifications } from "@/modules/metis-shell";

import { log } from "./log";
import { readSettings } from "./settings";
import { handleLink, reconnectOrRefresh, reopenServerPage, route, setNetworkOnline } from "./shell";
import { checkForUpdatesIfDue } from "./update";

const WIDGET_REFRESH_DELAY_MS = 5000;

let started = false;

export function startShell() {
  if (started) {
    void Linking.getInitialURL().then((link) => {
      log("app reopened", { launchedWithLink: Boolean(link) });
      if (link) void handleLink(link, "reopen");
      else reopenServerPage();
    });
    return;
  }
  started = true;
  setMailNotifications(readSettings().mailNotifications);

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
    void handleLink(url, "open-url");
  });

  void Linking.getInitialURL().then(async (link) => {
    log("app started", { launchedWithLink: Boolean(link) });
    if (!link || !(await handleLink(link, "launch"))) await route();
  });

  void checkForUpdatesIfDue("start");
}

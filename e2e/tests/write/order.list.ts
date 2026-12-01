import { test } from "../fixtures";
import accountSpecs from "./accounts.spec";
import assistantSpecs from "./assistant.spec";
import calendarSpecs from "./calendar.spec";
import contactSpecs from "./contacts.spec";
import dashboardSpecs from "./dashboard.spec";
import decisionSpecs from "./decision.spec";
import driveSpecs from "./drives.spec";
import mailFilterSpecs from "./mail-filters.spec";
import mailSpecs from "./mail.spec";
import mcpConformanceSpecs from "./mcp-conformance.spec";
import mcpSpecs from "./mcp.spec";
import memberSpecs from "./members.spec";
import { inPart } from "./parts";
import passkeySpecs from "./passkeys.spec";
import settingsSpecs from "./settings.spec";
import shellCacheSpecs from "./shell-cache.spec";
import signatureSpecs from "./signatures.spec";
import suggestionLimitSpecs from "./suggestion-limits.spec";
import updateSpecs from "./updates.spec";
import workflowSpecs from "./workflows.spec";

const GROUPS = [
  ["workflows", workflowSpecs, "1"],
  ["decision", decisionSpecs, "1"],
  ["mcp-conformance", mcpConformanceSpecs, "1"],
  ["mcp", mcpSpecs, "1"],
  ["drives", driveSpecs, "1"],
  ["calendar", calendarSpecs, "1"],
  ["contacts", contactSpecs, "1"],
  ["mail", mailSpecs, "2"],
  ["accounts", accountSpecs, "1"],
  ["assistant", assistantSpecs, "1"],
  ["members", memberSpecs, "1"],
  ["settings", settingsSpecs, "2"],
  ["passkeys", passkeySpecs, "1"],
  ["signatures", signatureSpecs, "1"],
  ["dashboard", dashboardSpecs, "2"],
  ["updates", updateSpecs, "2"],
  ["mail filters", mailFilterSpecs, "1"],
  ["shell cache", shellCacheSpecs, "1"],
  ["suggestion limits", suggestionLimitSpecs, "2"],
] as const;

for (const [name, specs, part] of GROUPS) {
  if (inPart(part)) test.describe(name, specs);
}

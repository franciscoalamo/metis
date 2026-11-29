import { describe, expect, test } from "bun:test";

import { widgetScope } from "./widget-scope";

describe("widgetScope", () => {
  const server = "https://mail.example.com";

  test("uses an explicit workspace and mailbox, including all mailboxes", () => {
    expect(widgetScope(`${server}/w/team/m/all/inbox?mail=123`, server)).toEqual({
      server,
      workspaceSlug: "team",
      mailboxSlug: "all",
    });
    expect(widgetScope(`${server}/w/team/m/personal/sent`, server)?.mailboxSlug).toBe("personal");
  });

  test("rejects unpaired, cross-origin, malformed and non-mail URLs", () => {
    for (const raw of [
      "https://other.example.com/w/team/m/all/inbox",
      `${server}/w/team/d/all`,
      `${server}/w/team/m/`,
      `${server}/w/team/m/%zz`,
      "not a URL",
    ]) {
      expect(widgetScope(raw, server)).toBeNull();
    }
    expect(widgetScope(`${server}/w/team/m/all/inbox`, null)).toBeNull();
  });
});

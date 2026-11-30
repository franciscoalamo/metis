package expo.modules.metisshell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class InboxWidgetMessageTest {
  @Test fun parsesProviderDatesWithTheirTimezone() {
    val expected = Instant.parse("2026-11-29T19:34:00Z").toEpochMilli()
    listOf(
      "2026-11-29T19:34:00.000Z",
      "2026-11-29T19:34:00Z",
      "2026-11-29T20:34:00+01:00",
      "Sun, 29 Nov 2026 19:34:00 +0000",
      "Sun, 29 Nov 2026 11:34:00 -0800 (PST)",
      "29 Nov 2026 20:34:00 +0100",
      "Sun, 29 Nov 2026 19:34 +0000",
      "29 Nov 2026 19:34 +0000",
      "Sun Nov 29 2026 19:34:00 GMT+0000 (Coordinated Universal Time)",
      "Sun Nov 29 2026 20:34:00 GMT+0100 (Central European Standard Time)",
    ).forEach { raw -> assertEquals(raw, expected, parseWidgetMessageDate(raw)?.time) }
  }

  @Test fun rejectsMissingAndInvalidDates() {
    listOf("", "not a date", "2026-02-30T19:34:00Z").forEach { raw ->
      assertNull(raw, parseWidgetMessageDate(raw))
    }
  }

  @Test fun resolvesSavedTagNamesAndColors() {
    assertEquals(WidgetLabel("Action Required", "#C0392B"), resolveWidgetLabel("action_required", emptyMap()))
    assertEquals(WidgetLabel("Promo", "#A56BC0"), resolveWidgetLabel("promotional", emptyMap()))
    val custom = mapOf(
      "clients" to WidgetLabel("Clients", "blue"),
      "project" to WidgetLabel("Project", "#123abc"),
      "navy" to WidgetLabel("Planning", "navy"),
      "invalid" to WidgetLabel("Legacy", "invalid-color"),
    )
    assertEquals(WidgetLabel("Clients", "#3B82F6"), resolveWidgetLabel("clients", custom))
    assertEquals(WidgetLabel("Project", "#123abc"), resolveWidgetLabel("project", custom))
    assertEquals(WidgetLabel("Planning", "#4056A1"), resolveWidgetLabel("navy", custom))
    assertEquals(WidgetLabel("Legacy", "#9CA3AF"), resolveWidgetLabel("invalid", custom))
  }

  @Test fun omitsUnassignedAndUnknownTags() {
    listOf(null, "", "INBOX", "CATEGORY_UPDATES", "Label_123", "deleted-custom-label").forEach { key ->
      assertNull(key, resolveWidgetLabel(key, emptyMap()))
    }
  }

  @Test fun notifiesOnlyUnreadMailThatArrivedAfterTheLastUpdate() {
    val previous = InboxSeen(setOf("a", "b"), 200, true)
    val rows = listOf(
      InboxRow("new", true, 400L),
      InboxRow("read", false, 390L),
      InboxRow("a", true, 300L),
      InboxRow("slid-in", true, 100L),
      InboxRow("undated", true, null),
    )
    assertEquals(listOf("new"), newMail(previous, rows))
    assertEquals(listOf("new", "slid-in"), newMail(InboxSeen(setOf("a", "b"), 200, false), rows))
    assertEquals(emptyList<String>(), newMail(null, rows))
  }

  @Test fun staysQuietAboutAMailboxThatCouldNotBeReadLastTime() {
    val previous = InboxSeen(setOf("a"), 100, false, setOf("gmail"))
    val rows = listOf(InboxRow("back", true, 300L, "gmail"), InboxRow("new", true, 400L, "imap"))
    assertEquals(listOf("new"), newMail(previous, rows))
  }
}

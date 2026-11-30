package expo.modules.metisshell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.StringReader

class InboxWidgetEventsTest {
  private fun events(stream: String): List<WidgetEvent> {
    val reader = StringReader(stream)
    val parser = WidgetEventParser()
    return generateSequence { readEventLine(reader) }.mapNotNull { parser.line(it) }.toList()
  }

  @Test fun readsMailboxChangesFromTheServerStream() {
    val stream = ": \n\n" +
      "event: message\ndata: {\"json\":{\"kind\":\"ready\"}}\n\n" +
      ": \n\n: \n\n" +
      "event: message\r\ndata: {\"json\":{\"kind\":\"changed\"},\"meta\":[]}\r\n\r\n" +
      "event: message\ndata: {\"json\":{\"kind\":\"other\"}}\n\n" +
      "event: done\ndata: \n\n"
    assertEquals(listOf(WidgetEvent.CHANGED, WidgetEvent.CHANGED, WidgetEvent.DONE), events(stream))
  }

  @Test fun reportsStreamErrors() {
    assertEquals(listOf(WidgetEvent.ERROR), events("event: error\ndata: {\"json\":{\"code\":\"NOT_FOUND\"}}\n\n"))
  }

  @Test fun rejectsOversizedLinesAndEvents() {
    assertThrows(IllegalArgumentException::class.java) { readEventLine(StringReader("x".repeat(9_000))) }
    val parser = WidgetEventParser()
    assertThrows(IllegalArgumentException::class.java) {
      repeat(10) { parser.line("data: ${"x".repeat(1_000)}") }
    }
  }
}

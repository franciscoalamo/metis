package expo.modules.metisshell

import java.io.Reader

internal enum class WidgetEvent { CHANGED, DONE, ERROR }

private val CHANGE_KIND = Regex("\"kind\"\\s*:\\s*\"(ready|changed)\"")

internal class WidgetEventParser(private val limit: Int = 4_096) {
  private var event = ""
  private val data = StringBuilder()

  fun line(line: String): WidgetEvent? {
    if (line.isNotEmpty()) {
      if (line.startsWith("event:")) event = line.substring(6).trim()
      else if (line.startsWith("data:")) {
        data.append(line.substring(5).trim())
        require(data.length <= limit)
      }
      return null
    }
    val name = event
    val payload = data.toString()
    event = ""
    data.setLength(0)
    return when {
      name == "done" || name == "close" -> WidgetEvent.DONE
      name == "error" -> WidgetEvent.ERROR
      (name.isEmpty() || name == "message") && CHANGE_KIND.containsMatchIn(payload) -> WidgetEvent.CHANGED
      else -> null
    }
  }
}

internal fun readEventLine(reader: Reader, limit: Int = 8_192): String? {
  val line = StringBuilder()
  while (true) {
    val next = reader.read()
    if (next == -1) return if (line.isEmpty()) null else line.toString()
    if (next == '\n'.code) return line.toString()
    if (next == '\r'.code) continue
    require(line.length < limit)
    line.append(next.toChar())
  }
}

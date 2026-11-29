package expo.modules.metisshell

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class WidgetLabel(val name: String, val color: String)

private val widgetLabels = mapOf(
  "action_required" to WidgetLabel("Action Required", "#C0392B"),
  "work" to WidgetLabel("Work", "#5BA3D4"),
  "personal" to WidgetLabel("Personal", "#63D6BC"),
  "transactions" to WidgetLabel("Transactions", "#27AE60"),
  "updates" to WidgetLabel("Updates", "#6C7FD8"),
  "newsletter" to WidgetLabel("Newsletter", "#9A9484"),
  "promotional" to WidgetLabel("Promo", "#A56BC0"),
  "social" to WidgetLabel("Social", "#3AA6A6"),
)

private val widgetLabelColors = mapOf(
  "red" to "#EF4444", "orange" to "#F97316", "amber" to "#F59E0B",
  "yellow" to "#EAB308", "green" to "#22C55E", "teal" to "#14B8A6",
  "cyan" to "#06B6D4", "blue" to "#3B82F6", "indigo" to "#6366F1",
  "purple" to "#A855F7", "pink" to "#EC4899", "navy" to "#4056A1",
  "gray" to "#9CA3AF",
)

internal fun resolveWidgetLabel(key: String?, custom: Map<String, WidgetLabel>): WidgetLabel? {
  val label = widgetLabels[key] ?: custom[key] ?: return null
  val color = widgetLabelColors[label.color] ?: label.color.takeIf { it.matches(Regex("#[0-9a-fA-F]{6}")) } ?: "#9CA3AF"
  return WidgetLabel(label.name.take(120), color)
}

internal fun parseWidgetMessageDate(raw: String): Date? {
  val patterns = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    "yyyy-MM-dd'T'HH:mm:ssXXX",
    "EEE, d MMM yyyy HH:mm:ss Z",
    "d MMM yyyy HH:mm:ss Z",
    "EEE, d MMM yyyy HH:mm Z",
    "d MMM yyyy HH:mm Z",
    "EEE MMM d yyyy HH:mm:ss 'GMT'Z",
  )
  return patterns.firstNotNullOfOrNull { pattern ->
    try {
      SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(raw.trim())
    } catch (_: Exception) { null }
  }
}
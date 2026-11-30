package expo.modules.metisshell

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import org.json.JSONObject

internal class InboxSeen(
  val ids: Set<String>,
  val oldest: Long,
  val full: Boolean,
  val failed: Set<String> = emptySet(),
)

internal class InboxRow(val id: String, val unread: Boolean, val date: Long?, val mailbox: String = "")

internal fun newMail(previous: InboxSeen?, rows: List<InboxRow>): List<String> {
  if (previous == null) return emptyList()
  return rows.filter { row ->
    row.unread && row.id !in previous.ids && row.date != null && (!previous.full || row.date > previous.oldest) &&
      row.mailbox !in previous.failed
  }.map { it.id }
}

internal object InboxMailNotifier {
  private const val CHANNEL = "metis.inbox-widget.mail"
  private const val MAIL_ID = 7302
  private const val MAX_PER_UPDATE = 5
  private const val RECENT = 200
  private val seen = HashMap<InboxScope, InboxSeen>()
  private val recent = LinkedHashSet<String>()

  private fun prefs(context: Context) = context.getSharedPreferences("metis.inbox-notify", Context.MODE_PRIVATE)

  fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)

  fun setEnabled(context: Context, enabled: Boolean) {
    if (enabled(context) == enabled) return
    prefs(context).edit().putBoolean("enabled", enabled).apply()
    if (!enabled) cancel(context)
    InboxWidgetLive.sync(context)
  }

  fun clear(context: Context) {
    synchronized(this) {
      seen.clear()
      recent.clear()
    }
    cancel(context)
  }

  fun prune(shown: Set<InboxScope>) = synchronized(this) {
    seen.keys.retainAll(shown)
  }

  private fun cancel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= 23) {
      manager.activeNotifications.filter { it.id == MAIL_ID && it.tag != null }.forEach { manager.cancel(it.tag, it.id) }
    }
  }

  fun onSnapshot(context: Context, snapshot: InboxSnapshot) {
    if (snapshot.error != null) return
    val scope = InboxScope.parse(JSONObject(snapshot.config))
    val rows = snapshot.rows.map { email ->
      InboxRow(email.getString("id"), !email.optBoolean("isRead", true),
        parseWidgetMessageDate(email.optString("date"))?.time, email.optString("mailboxId"))
    }
    val fresh: List<JSONObject>
    synchronized(this) {
      val previous = seen[scope]
      val ids = newMail(previous, rows).toSet()
      seen[scope] = InboxSeen(rows.map { it.id }.toSet(), rows.mapNotNull { it.date }.minOrNull() ?: 0L,
        rows.size >= InboxWidgetData.LIMIT, snapshot.failed)
      fresh = snapshot.rows.filter { it.getString("id") in ids }.filter { email ->
        val key = "${email.optString("date")}|${email.optString("from")}|${email.optString("subject")}"
        recent.add(key).also { while (recent.size > RECENT) recent.remove(recent.first()) }
      }
    }
    if (fresh.isEmpty() || !enabled(context)) return
    val manager = context.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.metis_mail_channel),
        NotificationManager.IMPORTANCE_DEFAULT).apply { description = context.getString(R.string.metis_mail_channel_description) })
    }
    fresh.take(MAX_PER_UPDATE).reversed().forEach { email ->
      val id = email.getString("id")
      val sender = email.optString("fromName").ifBlank { email.optString("from") }.take(256)
      val subject = email.optString("subject").ifBlank { context.getString(R.string.metis_widget_no_subject) }.take(512)
      @Suppress("DEPRECATION")
      val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL) else Notification.Builder(context)
      val notification = builder.setSmallIcon(R.drawable.metis_widget_live)
        .setContentTitle(sender)
        .setContentText(subject)
        .setStyle(Notification.BigTextStyle().bigText("$subject\n${email.optString("snippet").take(300)}"))
        .setSubText(email.optString("mailboxEmail").ifBlank { null })
        .setCategory(Notification.CATEGORY_EMAIL)
        .setAutoCancel(true)
        .setShowWhen(true)
        .setWhen(parseWidgetMessageDate(email.optString("date"))?.time ?: System.currentTimeMillis())
        .setContentIntent(PendingIntent.getActivity(context, id.hashCode(),
          InboxWidget.openIntent(context, InboxWidgetData.messagePath(scope, email)),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        .build()
      manager.notify(id, MAIL_ID, notification)
    }
  }
}

package expo.modules.metisshell

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateFormat
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject

internal class InboxSnapshot(
  val config: String,
  val rows: List<JSONObject>,
  val labels: Map<String, WidgetLabel>,
  val warning: String?,
  val error: String?,
  val failed: Set<String>,
)

internal object InboxWidgetData {
  const val LIMIT = 25
  private val snapshots = HashMap<Int, InboxSnapshot>()
  private val reset = HashSet<Int>()
  private val titles = HashMap<InboxScope, String>()

  fun title(scope: InboxScope): String = synchronized(InboxWidgetStore) { titles[scope] } ?: scope.label()

  fun rememberTitle(scope: InboxScope, title: String) = synchronized(InboxWidgetStore) { titles[scope] = title }

  fun request(scope: InboxScope, procedure: String): JSONObject = fetch(scope, { true }, procedure)

  private fun loadTitle(scope: InboxScope, current: () -> Boolean) {
    if (synchronized(InboxWidgetStore) { scope in titles }) return
    try {
      val workspaces = fetch(scope, current, "workspaces/list").getJSONArray("workspaces")
      val workspace = (0 until workspaces.length()).map { workspaces.getJSONObject(it) }
        .firstOrNull { it.optString("slug") == scope.workspaceSlug }?.optString("name")?.ifBlank { null } ?: return
      val mailbox = if (scope.mailboxSlug == "all") "All mailboxes" else {
        val mailboxes = fetch(scope, current, "workspaceMailboxes/list").getJSONArray("mailboxes")
        (0 until mailboxes.length()).map { mailboxes.getJSONObject(it) }
          .firstOrNull { it.optString("slug") == scope.mailboxSlug }?.optString("email")?.ifBlank { null } ?: scope.mailboxSlug
      }
      synchronized(InboxWidgetStore) { if (current()) titles[scope] = "$workspace / $mailbox" }
    } catch (_: Exception) {}
  }

  fun snapshot(context: Context, id: Int): InboxSnapshot? = synchronized(InboxWidgetStore) {
    snapshots[id]?.takeIf { it.config == InboxWidgetStore.config(context, id) }
  }

  fun forget(id: Int) = synchronized(InboxWidgetStore) {
    snapshots.remove(id)
    reset.add(id)
  }

  fun clear() = synchronized(InboxWidgetStore) {
    snapshots.clear()
    titles.clear()
  }

  fun takeReset(id: Int): Boolean = synchronized(InboxWidgetStore) { reset.remove(id) }

  fun load(context: Context, id: Int): InboxSnapshot? {
    val requested = InboxWidgetStore.config(context, id) ?: return null
    val scope = InboxScope.parse(JSONObject(requested))
    val current = { InboxWidgetStore.config(context, id) == requested }
    var rows = emptyList<JSONObject>()
    var labels = emptyMap<String, WidgetLabel>()
    var warning: String? = null
    var error: String? = null
    var failed = emptySet<String>()
    try {
      val response = fetch(scope, current, "mail/messages/list", JSONObject().put("folder", "inbox").put("limit", LIMIT))
      val emails = response.getJSONArray("emails")
      rows = List(minOf(emails.length(), LIMIT)) { emails.getJSONObject(it) }
      val errors = response.optJSONArray("mailboxErrors")
      failed = (0 until (errors?.length() ?: 0)).mapNotNull { errors?.optJSONObject(it)?.optString("mailboxId") }.toSet()
      loadTitle(scope, current)
      if ((errors?.length() ?: 0) > 0) warning = context.getString(R.string.metis_widget_partial)
      if (rows.isNotEmpty()) {
        try {
          val assigned = fetch(scope, current, "mail/labels/getMap").getJSONObject("labels")
          val definitions = fetch(scope, current, "mail/customLabels/list").getJSONArray("labels")
          val custom = (0 until definitions.length()).associate { index ->
            val definition = definitions.getJSONObject(index)
            definition.getString("key") to WidgetLabel(definition.getString("name"), definition.getString("color"))
          }
          labels = rows.mapNotNull { email ->
            val messageId = email.getString("id")
            val key = assigned.optJSONObject(messageId)?.optString("label")
            resolveWidgetLabel(key, custom)?.let { messageId to it }
          }.toMap()
        } catch (failure: WidgetRequestException) {
          if (failure.status == 401 || failure.status == 403) throw failure
          warning = context.getString(R.string.metis_widget_tags_unavailable)
        } catch (_: Exception) {
          warning = context.getString(R.string.metis_widget_tags_unavailable)
        }
      }
    } catch (failure: WidgetRequestException) {
      rows = emptyList()
      labels = emptyMap()
      error = context.getString(if (failure.status == 401 || failure.status == 403) R.string.metis_widget_signin
        else if (failure.status == 404) R.string.metis_widget_unavailable else R.string.metis_widget_retry)
    } catch (_: Exception) {
      rows = emptyList()
      labels = emptyMap()
      error = context.getString(R.string.metis_widget_retry)
    }
    synchronized(InboxWidgetStore) {
      if (!current()) return null
      val snapshot = InboxSnapshot(requested, rows, labels, warning, error, failed)
      snapshots[id] = snapshot
      if (error == null) InboxWidgetStore.recordUpdate(context, id)
      InboxMailNotifier.onSnapshot(context, snapshot)
      return snapshot
    }
  }

  fun messagePath(scope: InboxScope, email: JSONObject): String {
    val threadId = email.optString("threadId").ifBlank { email.getString("id") }
    return "${scope.path()}?message=${Uri.encode(email.getString("id"))}&thread=${Uri.encode(threadId)}"
  }

  private fun fetch(scope: InboxScope, current: () -> Boolean, procedure: String, input: JSONObject = JSONObject()): JSONObject {
    if (!current()) throw WidgetRequestException(401)
    val call = InboxWidgetHttp.post(scope, procedure, input, 8000)
    try {
      val text = call.connection.inputStream.bufferedReader().use { reader ->
        val output = StringBuilder()
        val buffer = CharArray(4096)
        var count = reader.read(buffer)
        while (count != -1) {
          output.append(buffer, 0, count)
          require(output.length <= 1_048_576)
          count = reader.read(buffer)
        }
        output.toString()
      }
      val response = JSONObject(text).getJSONObject("json")
      call.keepCookies(current)
      return response
    } finally {
      call.connection.disconnect()
    }
  }

  fun status(context: Context, id: Int, snapshot: InboxSnapshot?): String {
    if (snapshot?.error != null) return snapshot.error
    return listOfNotNull(InboxWidgetStore.lastUpdated(context, id).ifBlank { null }, snapshot?.warning).joinToString(" \u00b7 ")
  }

  fun empty(context: Context, snapshot: InboxSnapshot?): String {
    if (snapshot == null) return ""
    return snapshot.error ?: snapshot.warning ?: context.getString(R.string.metis_widget_no_mail)
  }

  fun row(context: Context, snapshot: InboxSnapshot, position: Int): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.metis_inbox_widget_row)
    val email = snapshot.rows.getOrNull(position) ?: return views
    val scope = InboxScope.parse(JSONObject(snapshot.config))
    val unread = !email.optBoolean("isRead", true)
    fun styled(text: String): SpannableString = SpannableString(text).apply {
      if (unread) setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val sender = email.optString("fromName").ifBlank { email.optString("from") }.take(256)
    views.setTextViewText(R.id.metis_widget_sender, styled(sender))
    views.setTextViewText(R.id.metis_widget_subject, styled(email.optString("subject").ifBlank { context.getString(R.string.metis_widget_no_subject) }.take(512)))
    views.setTextViewText(R.id.metis_widget_snippet, email.optString("snippet").take(300))
    views.setTextViewText(R.id.metis_widget_unread, if (unread) "\u25cf" else "")
    val timestamp = parseWidgetMessageDate(email.optString("date"))
    val date = timestamp?.let {
      "${DateFormat.getDateFormat(context).format(it)}  ${DateFormat.getTimeFormat(context).format(it)}"
    } ?: email.optString("date").take(80)
    views.setTextViewText(R.id.metis_widget_date, date)
    val mailbox = if (scope.mailboxSlug == "all") email.optString("mailboxEmail").take(254) else ""
    views.setViewVisibility(R.id.metis_widget_mailbox, if (mailbox.isBlank()) View.GONE else View.VISIBLE)
    views.setTextViewText(R.id.metis_widget_mailbox, mailbox)
    val label = snapshot.labels[email.getString("id")]
    views.setViewVisibility(R.id.metis_widget_tag, if (label == null) View.GONE else View.VISIBLE)
    if (label != null) {
      val tag = SpannableString("\u25cf ${label.name}").apply {
        setSpan(ForegroundColorSpan(Color.parseColor(label.color)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
      }
      views.setTextViewText(R.id.metis_widget_tag, tag)
    }
    val data = Uri.Builder().scheme("metis-suite").authority("open")
      .appendQueryParameter("path", messagePath(scope, email)).build()
    views.setOnClickFillInIntent(R.id.metis_widget_row, Intent().setData(data))
    return views
  }
}

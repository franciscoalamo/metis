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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors

internal class InboxSnapshot(
  val config: String,
  val rows: List<JSONObject>,
  val labels: Map<String, WidgetLabel>,
  val warning: String?,
  val error: String?,
  val failed: Set<String>,
  val loading: List<String> = emptyList(),
)

private class WidgetMailbox(val id: String, val slug: String, val email: String)

private class MailboxRead(val mailbox: WidgetMailbox, val rows: List<JSONObject>?, val status: Int)

private class InboxRead(val rows: List<JSONObject>, val failed: Set<String>)

internal object InboxWidgetCache {
  private fun dir(context: Context) = File(context.noBackupFilesDir, "inbox-widget")
  private fun file(context: Context, id: Int) = File(dir(context), "$id.json")

  fun read(context: Context, id: Int): InboxSnapshot? = try {
    val json = JSONObject(file(context, id).readText())
    val rows = json.getJSONArray("rows")
    val labels = json.getJSONObject("labels")
    val failed = json.getJSONArray("failed")
    InboxSnapshot(
      json.getString("config"),
      List(rows.length()) { rows.getJSONObject(it) },
      labels.keys().asSequence().associateWith { key ->
        labels.getJSONObject(key).let { WidgetLabel(it.getString("name"), it.getString("color")) }
      },
      json.optString("warning").ifBlank { null },
      null,
      List(failed.length()) { failed.getString(it) }.toSet(),
    )
  } catch (_: Exception) { null }

  fun write(context: Context, id: Int, snapshot: InboxSnapshot) {
    try {
      val labels = JSONObject()
      snapshot.labels.forEach { (key, label) -> labels.put(key, JSONObject().put("name", label.name).put("color", label.color)) }
      val json = JSONObject().put("config", snapshot.config).put("rows", JSONArray(snapshot.rows)).put("labels", labels)
        .put("warning", snapshot.warning ?: "").put("failed", JSONArray(snapshot.failed.toList()))
      dir(context).mkdirs()
      val temporary = File(dir(context), "$id.json.tmp")
      temporary.writeText(json.toString())
      if (!temporary.renameTo(file(context, id))) temporary.delete()
    } catch (_: Exception) {}
  }

  fun delete(context: Context, id: Int) {
    file(context, id).delete()
  }

  fun clear(context: Context) {
    dir(context).deleteRecursively()
  }
}

internal object InboxWidgetData {
  const val LIMIT = 25
  private const val ALL_MAILBOXES = "all"
  private val mailboxLoader = Executors.newFixedThreadPool(4)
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
    val config = InboxWidgetStore.config(context, id)
    (snapshots[id] ?: InboxWidgetCache.read(context, id)?.also { snapshots[id] = it })?.takeIf { it.config == config }
  }

  fun forget(context: Context, id: Int) = synchronized(InboxWidgetStore) {
    snapshots.remove(id)
    reset.add(id)
    InboxWidgetCache.delete(context, id)
  }

  fun clear(context: Context) = synchronized(InboxWidgetStore) {
    snapshots.clear()
    titles.clear()
    InboxWidgetCache.clear(context)
  }

  fun takeReset(id: Int): Boolean = synchronized(InboxWidgetStore) { reset.remove(id) }

  fun load(context: Context, id: Int, publish: () -> Unit = {}): InboxSnapshot? {
    val requested = InboxWidgetStore.config(context, id) ?: return null
    val scope = InboxScope.parse(JSONObject(requested))
    val current = { InboxWidgetStore.config(context, id) == requested }
    val previous = snapshot(context, id)
    var rows = emptyList<JSONObject>()
    var labels = emptyMap<String, WidgetLabel>()
    var warning: String? = null
    var error: String? = null
    var failed = emptySet<String>()
    try {
      val inbox = if (scope.mailboxSlug == ALL_MAILBOXES) readAll(id, scope, requested, current, previous, publish)
        else readOne(scope, current)
      rows = inbox.rows
      failed = inbox.failed
      loadTitle(scope, current)
      if (failed.isNotEmpty()) warning = context.getString(R.string.metis_widget_partial)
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
      val gone = failure.status == 401 || failure.status == 403 || failure.status == 404
      rows = if (gone) emptyList() else previous?.rows ?: emptyList()
      labels = if (gone) emptyMap() else previous?.labels ?: emptyMap()
      failed = if (gone) emptySet() else previous?.failed ?: emptySet()
      warning = null
      error = context.getString(if (failure.status == 401 || failure.status == 403) R.string.metis_widget_signin
        else if (failure.status == 404) R.string.metis_widget_unavailable else R.string.metis_widget_retry)
    } catch (_: Exception) {
      rows = previous?.rows ?: emptyList()
      labels = previous?.labels ?: emptyMap()
      failed = previous?.failed ?: emptySet()
      warning = null
      error = context.getString(R.string.metis_widget_retry)
    }
    synchronized(InboxWidgetStore) {
      if (!current()) return null
      val snapshot = InboxSnapshot(requested, rows, labels, warning, error, failed)
      snapshots[id] = snapshot
      if (error == null) {
        InboxWidgetStore.recordUpdate(context, id)
        InboxWidgetCache.write(context, id, snapshot)
      } else if (rows.isEmpty()) {
        InboxWidgetCache.delete(context, id)
      }
      InboxMailNotifier.onSnapshot(context, snapshot)
      return snapshot
    }
  }

  private fun readOne(scope: InboxScope, current: () -> Boolean): InboxRead {
    val response = fetch(scope, current, "mail/messages/list", JSONObject().put("folder", "inbox").put("limit", LIMIT))
    val emails = response.getJSONArray("emails")
    val errors = response.optJSONArray("mailboxErrors")
    return InboxRead(
      List(minOf(emails.length(), LIMIT)) { emails.getJSONObject(it) },
      (0 until (errors?.length() ?: 0)).mapNotNull { errors?.optJSONObject(it)?.optString("mailboxId") }.toSet(),
    )
  }

  private fun readAll(
    id: Int,
    scope: InboxScope,
    requested: String,
    current: () -> Boolean,
    previous: InboxSnapshot?,
    publish: () -> Unit,
  ): InboxRead {
    val list = fetch(scope, current, "workspaceMailboxes/list").getJSONArray("mailboxes")
    val mailboxes = (0 until list.length()).map { list.getJSONObject(it) }
      .map { WidgetMailbox(it.getString("mailboxId"), it.getString("slug"), it.optString("email")) }
    if (mailboxes.isEmpty()) throw WidgetRequestException(404)
    val pending = LinkedHashMap(mailboxes.associateBy { it.id })
    val loaded = HashMap<String, List<JSONObject>>()
    val failed = HashSet<String>()
    var signedOut = false
    fun merged(): List<JSONObject> =
      (loaded.values.flatten() + (previous?.rows ?: emptyList()).filter { it.optString("mailboxId") in pending })
        .sortedByDescending { parseWidgetMessageDate(it.optString("date"))?.time ?: 0L }.take(LIMIT)
    fun progress() {
      synchronized(InboxWidgetStore) {
        if (!current()) return
        snapshots[id] = InboxSnapshot(requested, merged(), previous?.labels ?: emptyMap(), null, null, failed.toSet(),
          pending.values.map { it.email.ifBlank { it.slug } })
      }
      publish()
    }
    val reads = ExecutorCompletionService<MailboxRead>(mailboxLoader)
    mailboxes.forEach { mailbox -> reads.submit { readMailbox(scope, mailbox, current) } }
    progress()
    repeat(mailboxes.size) {
      val read = reads.take().get()
      pending.remove(read.mailbox.id)
      when {
        read.rows != null -> loaded[read.mailbox.id] = read.rows
        read.status == 401 || read.status == 403 -> signedOut = true
        else -> failed.add(read.mailbox.id)
      }
      if (pending.isNotEmpty() && !signedOut) progress()
    }
    if (signedOut) throw WidgetRequestException(401)
    if (loaded.isEmpty()) throw WidgetRequestException(503)
    return InboxRead(merged(), failed)
  }

  private fun readMailbox(scope: InboxScope, mailbox: WidgetMailbox, current: () -> Boolean): MailboxRead = try {
    val response = fetch(InboxScope(scope.server, scope.workspaceSlug, mailbox.slug), current, "mail/messages/list",
      JSONObject().put("folder", "inbox").put("limit", LIMIT))
    val emails = response.getJSONArray("emails")
    MailboxRead(mailbox, List(minOf(emails.length(), LIMIT)) { tag(emails.getJSONObject(it), mailbox) }, 200)
  } catch (failure: WidgetRequestException) {
    MailboxRead(mailbox, null, failure.status)
  } catch (_: Exception) {
    MailboxRead(mailbox, null, 0)
  }

  private fun tag(email: JSONObject, mailbox: WidgetMailbox): JSONObject {
    email.put("id", "${mailbox.id}:${email.getString("id")}")
    val threadId = email.optString("threadId")
    if (threadId.isBlank()) email.remove("threadId") else email.put("threadId", "${mailbox.id}:$threadId")
    return email.put("mailboxId", mailbox.id).put("mailboxSlug", mailbox.slug).put("mailboxEmail", mailbox.email)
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

  private fun loadingText(context: Context, snapshot: InboxSnapshot): String =
    context.getString(R.string.metis_widget_loading_mailboxes, snapshot.loading.joinToString(", "))

  fun status(context: Context, id: Int, snapshot: InboxSnapshot?): String {
    if (snapshot?.error != null) return snapshot.error
    if (snapshot != null && snapshot.loading.isNotEmpty()) return loadingText(context, snapshot)
    return listOfNotNull(InboxWidgetStore.lastUpdated(context, id).ifBlank { null }, snapshot?.warning).joinToString(" \u00b7 ")
  }

  fun empty(context: Context, snapshot: InboxSnapshot?): String {
    if (snapshot == null) return ""
    if (snapshot.error == null && snapshot.loading.isNotEmpty()) return loadingText(context, snapshot)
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

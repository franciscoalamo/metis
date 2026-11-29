package expo.modules.metisshell

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import org.json.JSONObject

class InboxWidgetService : RemoteViewsService() {
  override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = InboxFactory(applicationContext,
    intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))
}

private class InboxFactory(private val context: Context, private val id: Int) : RemoteViewsService.RemoteViewsFactory {
  private var config: String? = null
  private var rows = emptyList<JSONObject>()
  private var labels = emptyMap<String, WidgetLabel>()

  override fun onCreate() {}
  override fun onDestroy() {
    rows = emptyList()
    labels = emptyMap()
  }
  override fun getCount() = if (config == InboxWidgetStore.config(context, id)) rows.size else 0
  override fun getViewTypeCount() = 1
  override fun hasStableIds() = false
  override fun getItemId(position: Int) = position.toLong()
  override fun getLoadingView(): RemoteViews? = null

  override fun onDataSetChanged() {
    val requested = InboxWidgetStore.config(context, id)
    config = requested
    rows = emptyList()
    labels = emptyMap()
    if (requested == null) return
    val scope = InboxScope.parse(JSONObject(requested))
    var status: String? = null
    var empty = context.getString(R.string.metis_widget_no_mail)
    var fetched = emptyList<JSONObject>()
    var fetchedLabels = emptyMap<String, WidgetLabel>()
    try {
      val response = fetch(scope, requested, "mail/messages/list", JSONObject().put("folder", "inbox").put("limit", 25))
      val emails = response.getJSONArray("emails")
      fetched = List(minOf(emails.length(), 25)) { emails.getJSONObject(it) }
      if ((response.optJSONArray("mailboxErrors")?.length() ?: 0) > 0) {
        status = context.getString(R.string.metis_widget_partial)
        empty = status
      }
      if (fetched.isNotEmpty()) {
        try {
          val assigned = fetch(scope, requested, "mail/labels/getMap").getJSONObject("labels")
          val definitions = fetch(scope, requested, "mail/customLabels/list").getJSONArray("labels")
          val custom = (0 until definitions.length()).associate { index ->
            val definition = definitions.getJSONObject(index)
            definition.getString("key") to WidgetLabel(definition.getString("name"), definition.getString("color"))
          }
          fetchedLabels = fetched.mapNotNull { email ->
            val messageId = email.getString("id")
            val key = assigned.optJSONObject(messageId)?.optString("label")
            resolveWidgetLabel(key, custom)?.let { messageId to it }
          }.toMap()
        } catch (error: WidgetRequestException) {
          if (error.status == 401 || error.status == 403) throw error
          status = context.getString(R.string.metis_widget_tags_unavailable)
        } catch (_: Exception) {
          status = context.getString(R.string.metis_widget_tags_unavailable)
        }
      }
    } catch (error: WidgetRequestException) {
      fetched = emptyList()
      empty = context.getString(if (error.status == 401 || error.status == 403) R.string.metis_widget_signin
        else if (error.status == 404) R.string.metis_widget_unavailable else R.string.metis_widget_retry)
      status = empty
    } catch (_: Exception) {
      fetched = emptyList()
      empty = context.getString(R.string.metis_widget_retry)
      status = empty
    }
    synchronized(InboxWidgetStore) {
      if (InboxWidgetStore.config(context, id) != requested) return
      rows = fetched
      labels = fetchedLabels
      if (status == null) InboxWidgetStore.recordUpdate(context, id)
      val views = RemoteViews(context.packageName, R.layout.metis_inbox_widget)
      views.setTextViewText(R.id.metis_widget_status, status ?: InboxWidgetStore.lastUpdated(context, id))
      views.setTextViewText(R.id.metis_widget_empty, empty)
      AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(id, views)
    }
  }

  private fun fetch(scope: InboxScope, requested: String, procedure: String, input: JSONObject = JSONObject()): JSONObject {
    if (InboxWidgetStore.config(context, id) != requested) throw WidgetRequestException(401)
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
      call.keepCookies { InboxWidgetStore.config(context, id) == requested }
      return response
    } finally {
      call.connection.disconnect()
    }
  }

  override fun getViewAt(position: Int): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.metis_inbox_widget_row)
    synchronized(InboxWidgetStore) {
      if (config != InboxWidgetStore.config(context, id)) return views
      val email = rows.getOrNull(position) ?: return views
      val scope = config?.let { InboxScope.parse(JSONObject(it)) } ?: return views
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
      val label = labels[email.getString("id")]
      views.setViewVisibility(R.id.metis_widget_tag, if (label == null) View.GONE else View.VISIBLE)
      if (label != null) {
        val tag = SpannableString("\u25cf ${label.name}").apply {
          setSpan(ForegroundColorSpan(Color.parseColor(label.color)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        views.setTextViewText(R.id.metis_widget_tag, tag)
      }
      val threadId = email.optString("threadId").ifBlank { email.getString("id") }
      val path = "${scope.path()}?message=${Uri.encode(email.getString("id"))}&thread=${Uri.encode(threadId)}"
      val data = Uri.Builder().scheme("metis-suite").authority("open").appendQueryParameter("path", path).build()
      views.setOnClickFillInIntent(R.id.metis_widget_row, Intent().setData(data))
    }
    return views
  }
}

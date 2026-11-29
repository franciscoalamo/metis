package expo.modules.metisshell

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class InboxScope(val server: String, val workspaceSlug: String, val mailboxSlug: String) {
  fun json() = JSONObject().put("server", server).put("workspaceSlug", workspaceSlug).put("mailboxSlug", mailboxSlug)
  fun path() = "/w/${Uri.encode(workspaceSlug)}/m/${Uri.encode(mailboxSlug)}/inbox"
  fun label() = "$workspaceSlug / ${if (mailboxSlug == "all") "All mailboxes" else mailboxSlug}"

  companion object {
    fun parse(json: JSONObject) = InboxScope(json.getString("server"), json.getString("workspaceSlug"), json.getString("mailboxSlug"))
  }
}

object InboxWidgetStore {
  private fun prefs(context: Context) = context.getSharedPreferences("metis.inbox-widget", Context.MODE_PRIVATE)

  @Synchronized fun remember(context: Context, scope: InboxScope) {
    val choices = choices(context).filter { it != scope && it.server == scope.server }.take(19)
    val json = JSONArray().put(scope.json())
    choices.forEach { json.put(it.json()) }
    prefs(context).edit().putString("choices", json.toString()).apply()
  }

  @Synchronized fun choices(context: Context): List<InboxScope> = try {
    val json = JSONArray(prefs(context).getString("choices", "[]"))
    List(json.length()) { InboxScope.parse(json.getJSONObject(it)) }
  } catch (_: Exception) { emptyList() }

  @Synchronized fun configure(context: Context, id: Int, scope: InboxScope) {
    prefs(context).edit().putString("widget.$id", scope.json().put("revision", UUID.randomUUID().toString()).toString())
      .remove("updated.$id").apply()
    InboxWidgetLive.sync(context)
  }

  @Synchronized fun config(context: Context, id: Int): String? = prefs(context).getString("widget.$id", null)

  @Synchronized fun scope(context: Context, id: Int): InboxScope? = try {
    config(context, id)?.let { InboxScope.parse(JSONObject(it)) }
  } catch (_: Exception) { null }

  @Synchronized fun scopes(context: Context): Set<InboxScope> = AppWidgetManager.getInstance(context)
    .getAppWidgetIds(ComponentName(context, InboxWidget::class.java)).toList().mapNotNull { scope(context, it) }.toSet()

  @Synchronized fun lastUpdated(context: Context, id: Int): String {
    val timestamp = prefs(context).getLong("updated.$id", 0)
    if (timestamp == 0L) return ""
    return "${context.getString(R.string.metis_widget_updated)} ${DateUtils.formatDateTime(context, timestamp,
      DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)}"
  }

  @Synchronized fun recordUpdate(context: Context, id: Int) {
    prefs(context).edit().putLong("updated.$id", System.currentTimeMillis()).apply()
  }

  @Synchronized fun remove(context: Context, id: Int) {
    prefs(context).edit().remove("widget.$id").remove("updated.$id").apply()
    InboxWidgetLive.sync(context)
  }

  @Synchronized fun clear(context: Context) {
    prefs(context).edit().clear().commit()
    InboxWidget.refreshAll(context)
    InboxWidgetLive.sync(context)
  }
}

class InboxWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    ids.forEach { refresh(context, it) }
    InboxWidgetLive.sync(context)
  }

  override fun onDeleted(context: Context, ids: IntArray) {
    ids.forEach { InboxWidgetStore.remove(context, it) }
  }

  companion object {
    fun refreshAll(context: Context) {
      AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, InboxWidget::class.java)).forEach { refresh(context, it) }
    }

    fun refreshScope(context: Context, scope: InboxScope) {
      AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, InboxWidget::class.java))
        .filter { InboxWidgetStore.scope(context, it) == scope }.forEach { refresh(context, it) }
    }

    fun openIntent(context: Context, path: String): Intent {
      val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()
      return launch.setAction(Intent.ACTION_VIEW)
        .setData(Uri.Builder().scheme("metis-suite").authority("open").appendQueryParameter("path", path).build())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    fun views(context: Context, id: Int, scope: InboxScope?): RemoteViews {
      val views = RemoteViews(context.packageName, R.layout.metis_inbox_widget)
      views.setTextViewText(R.id.metis_widget_account, scope?.label() ?: context.getString(R.string.metis_widget_choose))
      views.setTextViewText(R.id.metis_widget_status, InboxWidgetStore.lastUpdated(context, id))
      val configure = Intent(context, InboxWidgetConfigureActivity::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .setData(Uri.parse("metis-widget://configure/$id"))
      val configurePending = PendingIntent.getActivity(context, id, configure, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      views.setOnClickPendingIntent(R.id.metis_widget_account, configurePending)
      views.setOnClickPendingIntent(R.id.metis_widget_empty, configurePending)
      views.setOnClickPendingIntent(R.id.metis_widget_title, PendingIntent.getActivity(context, id,
        openIntent(context, scope?.path() ?: "/w"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
      val revision = InboxWidgetStore.config(context, id)?.let { JSONObject(it).getString("revision") } ?: ""
      val adapter = Intent(context, InboxWidgetService::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .setData(Uri.parse("metis-widget://list/$id").buildUpon().appendQueryParameter("revision", revision).build())
      views.setRemoteAdapter(R.id.metis_widget_list, adapter)
      views.setEmptyView(R.id.metis_widget_list, R.id.metis_widget_empty)
      val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
      if (launch != null) {
        launch.action = Intent.ACTION_VIEW
        launch.data = null
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        views.setPendingIntentTemplate(R.id.metis_widget_list, PendingIntent.getActivity(context, id, launch,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
      }
      views.setViewVisibility(R.id.metis_widget_list, if (scope == null) View.GONE else View.VISIBLE)
      if (scope == null) views.setViewVisibility(R.id.metis_widget_empty, View.VISIBLE)
      views.setTextViewText(R.id.metis_widget_empty, if (scope == null) context.getString(R.string.metis_widget_setup) else "")
      return views
    }

    fun refresh(context: Context, id: Int) {
      if (Looper.myLooper() != Looper.getMainLooper()) {
        Handler(Looper.getMainLooper()).post { refresh(context.applicationContext, id) }
        return
      }
      synchronized(InboxWidgetStore) {
        val config = InboxWidgetStore.config(context, id)
        val scope = config?.let { InboxScope.parse(JSONObject(it)) }
        val manager = AppWidgetManager.getInstance(context)
        val views = views(context, id, scope)
        manager.updateAppWidget(id, views)
        manager.notifyAppWidgetViewDataChanged(id, R.id.metis_widget_list)
      }
    }
  }
}
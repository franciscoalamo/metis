package expo.modules.metisshell

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class InboxWidgetService : RemoteViewsService() {
  override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = InboxFactory(applicationContext,
    intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))
}

private class InboxFactory(private val context: Context, private val id: Int) : RemoteViewsService.RemoteViewsFactory {
  private var snapshot: InboxSnapshot? = null

  private fun current() = snapshot?.takeIf { it.config == InboxWidgetStore.config(context, id) }

  override fun onCreate() {}
  override fun onDestroy() {
    snapshot = null
  }
  override fun getCount() = current()?.rows?.size ?: 0
  override fun getViewTypeCount() = 1
  override fun hasStableIds() = false
  override fun getItemId(position: Int) = position.toLong()
  override fun getLoadingView(): RemoteViews? = null

  override fun onDataSetChanged() {
    val cached = InboxWidgetData.snapshot(context, id)
    snapshot = cached ?: InboxWidgetData.load(context, id)
    if (cached == null && snapshot != null) InboxWidget.footer(context, id)
  }

  override fun getViewAt(position: Int): RemoteViews =
    current()?.let { InboxWidgetData.row(context, it, position) } ?: RemoteViews(context.packageName, R.layout.metis_inbox_widget_row)
}

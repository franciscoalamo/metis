package expo.modules.metisshell

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

class InboxWidgetConfigureActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setResult(RESULT_CANCELED)
    val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
    val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
    if (id == AppWidgetManager.INVALID_APPWIDGET_ID || info?.provider != ComponentName(this, InboxWidget::class.java)) {
      finish()
      return
    }
    val choices = InboxWidgetStore.choices(this)
    val dialog = AlertDialog.Builder(this).setTitle(R.string.metis_widget_choose)
      .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
      .setOnCancelListener { finish() }
    if (choices.isEmpty()) {
      dialog.setMessage(R.string.metis_widget_setup)
        .setPositiveButton(R.string.metis_widget_open) { _, _ ->
          startActivity(InboxWidget.openIntent(this, "/w"))
          finish()
        }
    } else {
      dialog.setItems(choices.map { "${InboxWidgetData.title(it)}\n${it.server}" }.toTypedArray()) { _, index ->
        val scope = choices[index]
        synchronized(InboxWidgetStore) {
          if (InboxWidgetStore.choices(this).contains(scope)) {
            InboxWidgetStore.configure(this, id, scope)
            InboxWidget.refresh(this, id)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
          }
        }
        finish()
      }
    }
    dialog.show()
  }
}
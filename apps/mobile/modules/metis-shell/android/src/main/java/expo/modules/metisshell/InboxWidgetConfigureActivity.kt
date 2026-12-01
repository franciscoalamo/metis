package expo.modules.metisshell

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

private class PickerChoice(val scope: InboxScope, val workspace: String, val primary: String, val detail: String, val all: Boolean)

private class PickerGroup(val workspace: String, val server: String, val choices: List<PickerChoice>)

private class CappedScrollView(context: Context, private val maxHeight: Int) : ScrollView(context) {
  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST))
  }
}

class InboxWidgetConfigureActivity : Activity() {
  private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
  private lateinit var list: LinearLayout
  private lateinit var notice: TextView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setResult(RESULT_CANCELED)
    widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
    val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
    if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || info?.provider != ComponentName(this, InboxWidget::class.java)) {
      finish()
      return
    }
    setContentView(frame())
    window.setLayout((resources.displayMetrics.widthPixels * 0.9).toInt().coerceAtMost(dp(480)), WRAP_CONTENT)
    val remembered = InboxWidgetStore.choices(this)
    if (remembered.isEmpty()) {
      showSetup()
      return
    }
    showLoading()
    Thread {
      val groups = try { load(remembered) } catch (_: Exception) { null }
      runOnUiThread {
        if (isFinishing || isDestroyed) return@runOnUiThread
        if (groups.isNullOrEmpty()) showRemembered(remembered) else showGroups(groups)
      }
    }.start()
  }

  private fun load(remembered: List<InboxScope>): List<PickerGroup> =
    remembered.groupBy { it.server }.flatMap { (server, scopes) ->
      val workspaces = InboxWidgetData.request(scopes.first(), "workspaces/list").getJSONArray("workspaces")
      (0 until workspaces.length()).map { workspaces.getJSONObject(it) }.map { workspace ->
        val slug = workspace.getString("slug")
        val name = workspace.optString("name").ifBlank { slug }
        val response = InboxWidgetData.request(InboxScope(server, slug, "all"), "workspaceMailboxes/list")
        val mailboxes = response.getJSONArray("mailboxes").let { array -> (0 until array.length()).map { array.getJSONObject(it) } }
        val choices = mutableListOf<PickerChoice>()
        if (mailboxes.size > 1) {
          choices += PickerChoice(InboxScope(server, slug, "all"), name, getString(R.string.metis_widget_all_inboxes),
            getString(R.string.metis_widget_all_inboxes_detail, mailboxes.size), true)
        }
        mailboxes.forEach { mailbox ->
          val mailboxSlug = mailbox.getString("slug")
          choices += PickerChoice(InboxScope(server, slug, mailboxSlug), name, mailbox.optString("email").ifBlank { mailboxSlug },
            provider(mailbox), false)
        }
        PickerGroup(name, server, choices)
      }
    }

  private fun provider(mailbox: JSONObject): String = when (val id = mailbox.optString("provider")) {
    "google" -> "Gmail"
    "microsoft" -> "Outlook"
    "imap" -> "IMAP"
    "" -> ""
    else -> id.replaceFirstChar { it.uppercase() }
  }

  private fun pick(choice: PickerChoice) {
    synchronized(InboxWidgetStore) {
      if (InboxWidgetStore.choices(this).none { it.server == choice.scope.server }) return finish()
      InboxWidgetStore.remember(this, choice.scope)
      InboxWidgetData.rememberTitle(choice.scope, "${choice.workspace} / ${choice.primary}")
      InboxWidgetStore.configure(this, widgetId, choice.scope)
      InboxWidget.refresh(this, widgetId)
      setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
    }
    finish()
  }

  private fun frame(): View {
    val root = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      background = rounded(color(R.color.metis_picker_background), dp(20).toFloat())
      setPadding(dp(20), dp(22), dp(20), dp(12))
    }
    root.addView(text(getString(R.string.metis_widget_choose), 20f, R.color.metis_picker_foreground, bold = true))
    root.addView(text(getString(R.string.metis_widget_choose_hint), 13f, R.color.metis_picker_muted).apply {
      setPadding(0, dp(4), 0, dp(12))
    })
    notice = text("", 12f, R.color.metis_picker_muted).apply {
      visibility = View.GONE
      setPadding(dp(12), dp(8), dp(12), dp(8))
      background = rounded(color(R.color.metis_picker_row), dp(10).toFloat())
    }
    root.addView(notice, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
    list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    root.addView(CappedScrollView(this, (resources.displayMetrics.heightPixels * 0.6).toInt()).apply {
      isVerticalScrollBarEnabled = false
      addView(list)
    })
    val actions = LinearLayout(this).apply { gravity = Gravity.END; setPadding(0, dp(8), 0, 0) }
    actions.addView(button(getString(android.R.string.cancel)) { finish() })
    root.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    return root
  }

  private fun showLoading() {
    list.removeAllViews()
    val row = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(4), dp(20), dp(4), dp(20))
    }
    row.addView(ProgressBar(this).apply { indeterminateTintList = ColorStateList.valueOf(color(R.color.metis_picker_accent)) },
      LinearLayout.LayoutParams(dp(24), dp(24)))
    row.addView(text(getString(R.string.metis_widget_loading), 14f, R.color.metis_picker_muted).apply { setPadding(dp(12), 0, 0, 0) })
    list.addView(row)
  }

  private fun showSetup() {
    list.removeAllViews()
    list.addView(text(getString(R.string.metis_widget_setup), 14f, R.color.metis_picker_foreground).apply { setPadding(0, dp(4), 0, dp(8)) })
    list.addView(button(getString(R.string.metis_widget_open)) {
      startActivity(InboxWidget.openIntent(this, "/w"))
      finish()
    })
  }

  private fun showRemembered(remembered: List<InboxScope>) {
    notice.text = getString(R.string.metis_widget_offline)
    notice.visibility = View.VISIBLE
    showGroups(remembered.groupBy { it.server }.map { (server, scopes) ->
      PickerGroup(host(server), server, scopes.map { scope ->
        val title = InboxWidgetData.title(scope)
        val workspace = title.substringBefore(" / ")
        val all = scope.mailboxSlug == "all"
        PickerChoice(scope, workspace, if (all) getString(R.string.metis_widget_all_inboxes) else title.substringAfter(" / "), workspace, all)
      })
    })
  }

  private fun showGroups(groups: List<PickerGroup>) {
    list.removeAllViews()
    val current = InboxWidgetStore.scope(this, widgetId)
    groups.forEachIndexed { index, group ->
      val header = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(2), if (index == 0) dp(4) else dp(16), dp(2), dp(8))
      }
      header.addView(text(group.workspace, 14f, R.color.metis_picker_foreground, bold = true))
      header.addView(text(host(group.server), 12f, R.color.metis_picker_muted))
      list.addView(header)
      if (group.choices.isEmpty()) {
        list.addView(text(getString(R.string.metis_widget_no_mailboxes), 13f, R.color.metis_picker_muted).apply { setPadding(dp(2), 0, 0, dp(4)) })
      }
      group.choices.forEach {
        list.addView(row(it, it.scope == current), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
      }
    }
  }

  private fun row(choice: PickerChoice, selected: Boolean): View {
    val radius = dp(14).toFloat()
    val row = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      setPadding(dp(12), dp(12), dp(12), dp(12))
      background = rounded(color(if (selected) R.color.metis_picker_accent_soft else R.color.metis_picker_row), radius).apply {
        setStroke(dp(1), color(if (selected) R.color.metis_picker_accent else R.color.metis_picker_border))
      }
      foreground = RippleDrawable(ColorStateList.valueOf(color(R.color.metis_picker_border)), null, rounded(0xFFFFFFFF.toInt(), radius))
      isClickable = true
      isFocusable = true
      contentDescription = "${choice.primary}, ${choice.workspace}"
      setOnClickListener { pick(choice) }
    }
    val initial = if (choice.all) "≡" else choice.primary.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "@"
    row.addView(TextView(this).apply {
      text = initial
      gravity = Gravity.CENTER
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      setTextColor(color(R.color.metis_picker_accent))
      background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color(R.color.metis_picker_accent_soft)) }
    }, LinearLayout.LayoutParams(dp(36), dp(36)))
    val labels = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(dp(12), 0, dp(8), 0)
    }
    labels.addView(text(choice.primary, 15f, R.color.metis_picker_foreground, bold = true).apply {
      maxLines = 1
      ellipsize = TextUtils.TruncateAt.MIDDLE
    })
    if (choice.detail.isNotBlank()) {
      labels.addView(text(choice.detail, 12f, R.color.metis_picker_muted).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
      })
    }
    row.addView(labels, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    if (selected) row.addView(text("✓", 16f, R.color.metis_picker_accent, bold = true))
    return row
  }

  private fun button(label: String, onClick: () -> Unit) = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
    text = label
    isAllCaps = false
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    setTextColor(color(R.color.metis_picker_accent))
    setOnClickListener { onClick() }
  }

  private fun text(value: String, size: Float, colorId: Int, bold: Boolean = false) = TextView(this).apply {
    text = value
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    setTextColor(color(colorId))
    if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
  }

  private fun rounded(fill: Int, radius: Float) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = radius
  }

  private fun host(server: String) = Uri.parse(server).host ?: server

  private fun color(id: Int) = getColor(id)

  private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

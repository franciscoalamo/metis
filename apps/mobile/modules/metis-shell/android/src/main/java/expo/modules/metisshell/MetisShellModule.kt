package expo.modules.metisshell

import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import expo.modules.kotlin.Promise
import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

private const val WIDGET_START_DELAY_MS = 5000L

class MetisShellModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("MetisShell")

    Events("onUpdateProgress")

    OnCreate {
      val context = appContext.reactContext?.applicationContext ?: return@OnCreate
      Handler(Looper.getMainLooper()).postDelayed({ InboxWidgetLive.sync(context) }, WIDGET_START_DELAY_MS)
    }

    Function("rememberWidgetMailbox") { server: String, workspaceSlug: String, mailboxSlug: String ->
      appContext.reactContext?.let { InboxWidgetStore.remember(it, InboxScope(server, workspaceSlug, mailboxSlug)) }
    }

    Function("setMailNotifications") { enabled: Boolean ->
      appContext.reactContext?.let { InboxMailNotifier.setEnabled(it, enabled) }
    }

    Function("clearInboxWidgets") {
      appContext.reactContext?.let { InboxWidgetStore.clear(it) }
    }

    Function("refreshInboxWidgets") {
      appContext.reactContext?.let {
        InboxWidget.refreshAll(it)
        InboxWidgetLive.sync(it)
      }
    }

    Function("setUpdateChecks") { repo: String?, enabled: Boolean ->
      appContext.reactContext?.let { UpdateCheck.schedule(it.applicationContext, repo, enabled) }
    }

    Function("markUpdateAnnounced") { version: String ->
      appContext.reactContext?.let { UpdateCheck.markAnnounced(it, version) }
    }

    AsyncFunction("installUpdate") { url: String, sha256: String, version: String ->
      val context = appContext.reactContext ?: throw IllegalStateException("no app context")
      AppUpdater.install(context, appContext.currentActivity, url, sha256, version) { downloaded, total ->
        sendEvent("onUpdateProgress", mapOf("downloaded" to downloaded.toDouble(), "total" to total.toDouble()))
      }
    }

    AsyncFunction("clearStorageData") { promise: Promise ->
      appContext.reactContext?.let { InboxWidgetStore.clear(it) }
      val cookies = CookieManager.getInstance()
      cookies.removeAllCookies { _ ->
        cookies.flush()
        WebStorage.getInstance().deleteAllData()
        clearHttpCache()
        promise.resolve()
      }
    }.runOnQueue(Queues.MAIN)

    AsyncFunction("clearCache") { promise: Promise ->
      WebStorage.getInstance().deleteAllData()
      clearHttpCache()
      promise.resolve()
    }.runOnQueue(Queues.MAIN)
  }

  private fun clearHttpCache() {
    val context = appContext.reactContext ?: return
    val webView = WebView(context)
    webView.clearCache(true)
    webView.destroy()
  }
}

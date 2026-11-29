package expo.modules.metisshell

import android.net.Uri
import android.webkit.CookieManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal class WidgetRequestException(val status: Int) : Exception()

internal class WidgetCall(val connection: HttpURLConnection, private val endpoint: String, private val cookies: String) {
  fun keepCookies(current: () -> Boolean) {
    synchronized(InboxWidgetStore) {
      val manager = CookieManager.getInstance()
      if (!current() || manager.getCookie(endpoint) != cookies) return
      connection.headerFields.filterKeys { it?.equals("Set-Cookie", ignoreCase = true) == true }
        .values.flatten().forEach { manager.setCookie(endpoint, it) }
      manager.flush()
    }
  }
}

internal object InboxWidgetHttp {
  fun post(scope: InboxScope, procedure: String, input: JSONObject, readTimeoutMs: Int, stream: Boolean = false): WidgetCall {
    val uri = Uri.parse(scope.server)
    require(uri.scheme == "https" || (uri.scheme == "http" && uri.host in listOf("localhost", "127.0.0.1")))
    require(uri.userInfo == null && uri.query == null && uri.fragment == null && uri.path.isNullOrEmpty())
    val endpoint = "${scope.server}/rpc/$procedure"
    val cookies = CookieManager.getInstance().getCookie(endpoint)
    if (cookies.isNullOrEmpty()) throw WidgetRequestException(401)
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
      connection.requestMethod = "POST"
      connection.instanceFollowRedirects = false
      connection.connectTimeout = 8000
      connection.readTimeout = readTimeoutMs
      connection.useCaches = false
      connection.doOutput = true
      connection.setRequestProperty("Content-Type", "application/json")
      connection.setRequestProperty("Origin", scope.server)
      connection.setRequestProperty("Cookie", cookies)
      if (stream) {
        connection.setRequestProperty("Accept", "text/event-stream")
        connection.setRequestProperty("Accept-Encoding", "identity")
      }
      input.put("workspaceSlug", scope.workspaceSlug).put("mailboxSlug", scope.mailboxSlug)
      connection.outputStream.use { it.write(JSONObject().put("json", input).toString().toByteArray(Charsets.UTF_8)) }
      if (connection.responseCode != 200) throw WidgetRequestException(connection.responseCode)
      return WidgetCall(connection, endpoint, cookies)
    } catch (error: Exception) {
      connection.disconnect()
      throw error
    }
  }
}

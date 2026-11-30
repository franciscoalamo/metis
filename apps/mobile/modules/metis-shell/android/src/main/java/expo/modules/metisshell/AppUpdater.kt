package expo.modules.metisshell

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class MetisUpdateFileProvider : FileProvider()

internal class UpdateDownloadException(message: String) : Exception(message)

internal object AppUpdater {
  private const val MAX_BYTES = 300L * 1024 * 1024
  private val SHA256 = Regex("^[0-9a-f]{64}$")

  fun install(context: Context, activity: Activity?, url: String, sha256: String): String {
    val source = Uri.parse(url)
    require(source.scheme == "https" && source.host == "github.com") { "update URL must be on github.com" }
    require(SHA256.matches(sha256)) { "update digest must be a SHA-256" }
    if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
      start(context, activity, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
      return "permission"
    }
    val file = download(context, url, sha256)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.metisupdates", file)
    start(context, activity, Intent(Intent.ACTION_VIEW)
      .setDataAndType(uri, "application/vnd.android.package-archive")
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    return "installing"
  }

  private fun start(context: Context, activity: Activity?, intent: Intent) {
    if (activity != null) activity.startActivity(intent)
    else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  private fun download(context: Context, url: String, sha256: String): File {
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, "metis-suite-update.apk")
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
      connection.connectTimeout = 15_000
      connection.readTimeout = 60_000
      connection.useCaches = false
      if (connection.responseCode != 200) throw UpdateDownloadException("download answered ${connection.responseCode}")
      if (connection.url.protocol != "https") throw UpdateDownloadException("download left HTTPS")
      val digest = MessageDigest.getInstance("SHA-256")
      var total = 0L
      connection.inputStream.use { input ->
        file.outputStream().use { output ->
          val buffer = ByteArray(64 * 1024)
          while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            total += count
            if (total > MAX_BYTES) throw UpdateDownloadException("download is too large")
            digest.update(buffer, 0, count)
            output.write(buffer, 0, count)
          }
        }
      }
      val actual = digest.digest().joinToString("") { "%02x".format(it) }
      if (actual != sha256) throw UpdateDownloadException("download does not match its published SHA-256")
      return file
    } catch (error: Exception) {
      file.delete()
      throw error
    } finally {
      connection.disconnect()
    }
  }
}

package expo.modules.metisshell

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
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
  private const val CHANNEL = "metis.app-update"
  private const val NOTIFICATION = 7303
  private const val REPORT_EVERY_MS = 250L
  private val SHA256 = Regex("^[0-9a-f]{64}$")

  fun install(
    context: Context,
    activity: Activity?,
    url: String,
    sha256: String,
    version: String,
    progress: (Long, Long) -> Unit,
  ): String {
    val source = Uri.parse(url)
    require(source.scheme == "https" && source.host == "github.com") { "update URL must be on github.com" }
    require(SHA256.matches(sha256)) { "update digest must be a SHA-256" }
    if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
      start(context, activity, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
      return "permission"
    }
    val notifier = ProgressNotifier(context, version)
    val file = try {
      download(context, url, sha256) { downloaded, total ->
        progress(downloaded, total)
        notifier.show(downloaded, total)
      }
    } finally {
      notifier.cancel()
    }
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

  private fun download(context: Context, url: String, sha256: String, progress: (Long, Long) -> Unit): File {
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
      val total = connection.contentLengthLong
      if (total > MAX_BYTES) throw UpdateDownloadException("download is too large")
      val digest = MessageDigest.getInstance("SHA-256")
      var downloaded = 0L
      var reportedAt = 0L
      progress(0, total)
      connection.inputStream.use { input ->
        file.outputStream().use { output ->
          val buffer = ByteArray(64 * 1024)
          while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            downloaded += count
            if (downloaded > MAX_BYTES) throw UpdateDownloadException("download is too large")
            digest.update(buffer, 0, count)
            output.write(buffer, 0, count)
            val now = SystemClock.elapsedRealtime()
            if (now - reportedAt >= REPORT_EVERY_MS) {
              reportedAt = now
              progress(downloaded, total)
            }
          }
        }
      }
      progress(downloaded, total)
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

  private class ProgressNotifier(private val context: Context, private val version: String) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var lastPercent = -1

    init {
      if (Build.VERSION.SDK_INT >= 26) {
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
          context.getString(R.string.metis_update_channel), NotificationManager.IMPORTANCE_LOW).apply {
          description = context.getString(R.string.metis_update_channel_description)
          setShowBadge(false)
        })
      }
    }

    fun show(downloaded: Long, total: Long) {
      val percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else -1
      if (percent == lastPercent && total > 0) return
      lastPercent = percent
      @Suppress("DEPRECATION")
      val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL)
        else Notification.Builder(context).setPriority(Notification.PRIORITY_LOW)
      val notification = builder.setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(context.getString(R.string.metis_update_downloading, version))
        .setContentText(if (total > 0) "$percent%" else formatMegabytes(downloaded))
        .setProgress(100, percent.coerceAtLeast(0), total <= 0)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build()
      try {
        manager.notify(NOTIFICATION, notification)
      } catch (_: SecurityException) {}
    }

    fun cancel() = manager.cancel(NOTIFICATION)

    private fun formatMegabytes(bytes: Long) = "%.1f MB".format(bytes / 1_048_576.0)
  }
}

package expo.modules.metisshell

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class UpdateCheckReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    val app = context.applicationContext
    Thread {
      try {
        UpdateCheck.run(app)
      } catch (error: Exception) {
        android.util.Log.w("MetisShell", "[update] background check failed: ${error.javaClass.simpleName}")
      } finally {
        pending.finish()
      }
    }.start()
  }
}

internal object UpdateCheck {
  private const val CHANNEL = "metis.app-update-available"
  private const val NOTIFICATION = 7304
  private const val APK = "metis-suite-universal-linux-android.apk"
  private val repoPattern = Regex("^[A-Za-z0-9-]+/[A-Za-z0-9._-]+$")
  private val tagPattern = Regex("^mobile-v(\\d+)\\.(\\d+)\\.(\\d+)$")

  private fun prefs(context: Context) = context.getSharedPreferences("metis.update-check", Context.MODE_PRIVATE)

  fun schedule(context: Context, repo: String?, enabled: Boolean) {
    if (!enabled || repo == null || !repoPattern.matches(repo)) {
      prefs(context).edit().remove("repo").apply()
      context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
      return
    }
    prefs(context).edit().putString("repo", repo).apply()
    reschedule(context)
  }

  fun reschedule(context: Context) {
    if (prefs(context).getString("repo", null) == null) return
    context.getSystemService(AlarmManager::class.java).setInexactRepeating(AlarmManager.ELAPSED_REALTIME,
      SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_HOUR, AlarmManager.INTERVAL_HOUR, alarm(context))
  }

  private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(context, NOTIFICATION,
    Intent(context, UpdateCheckReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

  fun markAnnounced(context: Context, version: String) {
    prefs(context).edit().putString("notified", version).apply()
    context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
  }

  fun run(context: Context) {
    val repo = prefs(context).getString("repo", null) ?: return
    val latest = latest(repo) ?: return
    val current = parse(context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: return) ?: return
    if (compare(latest, current) <= 0) return
    val version = latest.joinToString(".")
    if (prefs(context).getString("notified", null) == version) return
    if (notify(context, version)) prefs(context).edit().putString("notified", version).apply()
  }

  private fun latest(repo: String): List<Int>? {
    val connection = URL("https://api.github.com/repos/$repo/releases?per_page=20").openConnection() as HttpURLConnection
    try {
      connection.connectTimeout = 10_000
      connection.readTimeout = 15_000
      connection.setRequestProperty("Accept", "application/vnd.github+json")
      connection.setRequestProperty("User-Agent", "MetisSuite-Android")
      if (connection.responseCode != 200) return null
      val text = connection.inputStream.bufferedReader().use { it.readText() }
      require(text.length <= 4_194_304)
      val releases = JSONArray(text)
      return (0 until releases.length()).map { releases.getJSONObject(it) }
        .filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") }
        .filter { release ->
          val assets = release.optJSONArray("assets") ?: return@filter false
          (0 until assets.length()).any { assets.getJSONObject(it).optString("name") == APK }
        }
        .mapNotNull { release -> tagPattern.matchEntire(release.optString("tag_name"))?.groupValues?.drop(1)?.map { it.toInt() } }
        .maxWithOrNull(::compare)
    } finally {
      connection.disconnect()
    }
  }

  private fun parse(version: String): List<Int>? =
    Regex("^(\\d+)\\.(\\d+)\\.(\\d+)").find(version)?.groupValues?.drop(1)?.map { it.toInt() }

  private fun compare(a: List<Int>, b: List<Int>): Int =
    a.zip(b).map { (x, y) -> x.compareTo(y) }.firstOrNull { it != 0 } ?: 0

  private fun notify(context: Context, version: String): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.metis_update_available_channel),
        NotificationManager.IMPORTANCE_DEFAULT).apply { description = context.getString(R.string.metis_update_available_channel_description) })
    }
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()
    val intent = launch.setAction(Intent.ACTION_VIEW).setData(Uri.parse("metis-suite://update"))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val pending = PendingIntent.getActivity(context, NOTIFICATION, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    @Suppress("DEPRECATION")
    val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL) else Notification.Builder(context)
    val notification = builder
      .setSmallIcon(R.drawable.metis_widget_live)
      .setContentTitle(context.getString(R.string.metis_update_available_title, version))
      .setContentText(context.getString(R.string.metis_update_available_text))
      .setContentIntent(pending)
      .setAutoCancel(true)
      .build()
    manager.notify(NOTIFICATION, notification)
    return true
  }
}

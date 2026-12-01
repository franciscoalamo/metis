package expo.modules.metisshell

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

class InboxWidgetLive : Service() {
  private val main = Handler(Looper.getMainLooper())
  private val closer = Executors.newSingleThreadExecutor()
  private val streams = HashMap<InboxScope, Stream>()
  private var screen: BroadcastReceiver? = null
  private var network: ConnectivityManager.NetworkCallback? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    instance = this
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context, intent: Intent) = reconcile(intent.action == Intent.ACTION_SCREEN_ON)
    }
    val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    else registerReceiver(receiver, filter)
    screen = receiver
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(available: Network) {
        main.post { reconcile(true) }
      }
    }
    try {
      getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback)
      network = callback
    } catch (_: Exception) {}
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    try {
      foreground()
    } catch (_: Exception) {
      stopSelf()
      return START_NOT_STICKY
    }
    reconcile(true)
    return START_STICKY
  }

  override fun onDestroy() {
    if (instance === this) instance = null
    screen?.let { unregisterReceiver(it) }
    network?.let { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) }
    main.removeCallbacksAndMessages(null)
    streams.values.forEach { it.close() }
    streams.clear()
    closer.shutdown()
    super.onDestroy()
  }

  private fun foreground() {
    val manager = getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.metis_widget_live_channel),
        NotificationManager.IMPORTANCE_MIN).apply {
        description = getString(R.string.metis_widget_live_channel_description)
        setShowBadge(false)
      })
    }
    @Suppress("DEPRECATION")
    val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL)
      else Notification.Builder(this).setPriority(Notification.PRIORITY_MIN)
    val notification = builder.setSmallIcon(R.drawable.metis_widget_live)
      .setContentTitle(getString(R.string.metis_widget_live_title))
      .setContentText(getString(R.string.metis_widget_live_text))
      .setOngoing(true)
      .setContentIntent(PendingIntent.getActivity(this, 0, InboxWidget.openIntent(this, "/w"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
      .build()
    if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    else startForeground(NOTIFICATION, notification)
  }

  private fun reconcile(retry: Boolean) {
    val scopes = InboxWidgetStore.scopes(this)
    if (scopes.isEmpty()) {
      streams.values.forEach { it.close() }
      streams.clear()
      @Suppress("DEPRECATION")
      stopForeground(true)
      stopSelf()
      return
    }
    val awake = getSystemService(PowerManager::class.java).isInteractive
    val wanted = if (awake || InboxMailNotifier.enabled(this)) scopes else emptySet()
    streams.keys.filter { it !in wanted }.forEach { streams.remove(it)?.close() }
    wanted.filter { it !in streams }.forEach { scope -> streams[scope] = Stream(scope).also { it.start() } }
    if (retry) streams.values.forEach { it.wake() }
  }

  private inner class Stream(private val scope: InboxScope) : Thread("metis-inbox-live") {
    @Volatile private var closed = false
    @Volatile private var connection: HttpURLConnection? = null
    @Volatile private var refreshedAt = 0L
    private val signal = Semaphore(0)
    private val refresh = Runnable {
      if (closed) return@Runnable
      refreshedAt = System.currentTimeMillis()
      InboxWidget.refreshScope(this@InboxWidgetLive, scope)
    }

    fun close() {
      closed = true
      main.removeCallbacks(refresh)
      val open = connection
      if (open != null) closer.execute { open.disconnect() }
      wake()
    }

    fun wake() = signal.release()

    private fun pause(ms: Long?) {
      if (!closed) {
        if (ms == null) signal.acquire() else signal.tryAcquire(ms, TimeUnit.MILLISECONDS)
      }
      signal.drainPermits()
    }

    private fun changed() {
      main.removeCallbacks(refresh)
      main.postDelayed(refresh, maxOf(0L, refreshedAt + REFRESH_GAP_MS - System.currentTimeMillis()))
    }

    override fun run() {
      var delay = RETRY_MIN_MS
      while (!closed) {
        var status = 0
        val started = System.currentTimeMillis()
        try {
          signal.drainPermits()
          if (listen() && System.currentTimeMillis() - started >= STABLE_MS) {
            delay = RETRY_MIN_MS
            status = 200
          }
        } catch (error: WidgetRequestException) {
          status = error.status
        } catch (_: Exception) {}
        if (closed) return
        when (status) {
          200 -> pause(RETRY_MIN_MS)
          401, 403 -> {
            changed()
            pause(null)
          }
          404 -> pause(null)
          else -> {
            pause(delay)
            delay = minOf(delay * 2, RETRY_MAX_MS)
          }
        }
      }
    }

    private fun listen(): Boolean {
      val call = InboxWidgetHttp.post(scope, "mail/changes/watch", JSONObject(), READ_TIMEOUT_MS, true)
      connection = call.connection
      var reached = false
      try {
        if (closed) return reached
        call.keepCookies { !closed && scope in InboxWidgetStore.scopes(this@InboxWidgetLive) }
        call.connection.inputStream.bufferedReader().use { reader ->
          val parser = WidgetEventParser()
          while (!closed) {
            val line = readEventLine(reader) ?: return reached
            when (parser.line(line)) {
              WidgetEvent.CHANGED -> {
                reached = true
                changed()
              }
              WidgetEvent.DONE -> return reached
              WidgetEvent.ERROR -> throw WidgetRequestException(0)
              null -> {}
            }
          }
        }
        return reached
      } finally {
        connection = null
        call.connection.disconnect()
      }
    }
  }

  companion object {
    private const val CHANNEL = "metis.inbox-widget.live"
    private const val NOTIFICATION = 7301
    private const val READ_TIMEOUT_MS = 50_000
    private const val RETRY_MIN_MS = 2_000L
    private const val RETRY_MAX_MS = 300_000L
    private const val STABLE_MS = 60_000L
    private const val REFRESH_GAP_MS = 3_000L

    @Volatile private var instance: InboxWidgetLive? = null

    fun sync(context: Context) {
      val app = context.applicationContext
      Handler(Looper.getMainLooper()).post {
        val running = instance
        if (running != null) {
          running.reconcile(true)
          return@post
        }
        if (InboxWidgetStore.scopes(app).isEmpty()) return@post
        try {
          val intent = Intent(app, InboxWidgetLive::class.java)
          if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(intent) else app.startService(intent)
        } catch (_: Exception) {}
      }
    }
  }
}

class InboxWidgetBootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
      InboxWidgetLive.sync(context)
      UpdateCheck.reschedule(context)
    }
  }
}

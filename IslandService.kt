package com.santhosh.island

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager

/**
 * Foreground service that owns the overlay window and decides what the island shows:
 *   notification  >  playing media (compact / expanded)  >  hidden
 */
class IslandService : Service() {

    companion object {
        const val CHANNEL = "island_running"
    }

    private var wm: WindowManager? = null
    private var lp: WindowManager.LayoutParams? = null
    private var island: IslandView? = null
    private var watcher: MediaWatcher? = null
    private val h = Handler(Looper.getMainLooper())
    private val prefs: SharedPreferences by lazy { getSharedPreferences("island", MODE_PRIVATE) }

    private var media: MediaInfo? = null
    private var mediaShown = false
    private var note: NoteInfo? = null
    private var expanded = false
    private var mode = Mode.HIDDEN

    private val noteEnd = Runnable { note = null; render() }
    private val collapse = Runnable { expanded = false; render() }
    private val pausedHide = Runnable { mediaShown = false; expanded = false; render() }
    private val ticker = object : Runnable {
        override fun run() {
            val m = media
            if (m != null) island?.updateProgress(m)
            if (mode == Mode.EXPANDED) h.postDelayed(this, 500)
        }
    }
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "topDp") applyTop()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) return

        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
        wm = windowManager
        lp = params
        params.y = topPx()

        val v = IslandView(this, windowManager, params)
        v.onTap = { onTap() }
        v.onPlayPause = { watcher?.togglePlay(); bump() }
        v.onNext = { watcher?.next(); bump() }
        v.onPrev = { watcher?.prev(); bump() }
        windowManager.addView(v, params)
        island = v

        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        Hub.onNotification = { onNote(it) }
        watcher = MediaWatcher(this) { onMedia(it) }.also { it.start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (island == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        Hub.onNotification = null
        watcher?.stop()
        try { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) } catch (e: Exception) {}
        island?.let { try { wm?.removeView(it) } catch (e: Exception) {} }
        island = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Island running", NotificationManager.IMPORTANCE_MIN)
        )
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("Dynamic Island is running")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
        startForeground(1, n)
    }

    private fun topPx(): Int = (prefs.getInt("topDp", 2) * resources.displayMetrics.density).toInt()

    private fun applyTop() {
        val params = lp ?: return
        val v = island ?: return
        params.y = topPx()
        try { wm?.updateViewLayout(v, params) } catch (e: Exception) {}
    }

    // ---------- events ----------

    private fun onMedia(info: MediaInfo?) {
        media = info
        if (info == null) {
            h.removeCallbacks(pausedHide)
            mediaShown = false
            expanded = false
        } else if (info.playing) {
            h.removeCallbacks(pausedHide)
            mediaShown = true
        } else if (mediaShown) {
            // paused/stopped: keep the island a few seconds, then hide it
            h.removeCallbacks(pausedHide)
            h.postDelayed(pausedHide, 5000)
        }
        if (info != null && mediaShown) island?.bindMedia(info)
        render()
    }

    private fun onNote(n: NoteInfo) {
        note = n
        island?.bindNote(n)
        h.removeCallbacks(noteEnd)
        h.postDelayed(noteEnd, 4500)
        render()
    }

    private fun onTap() {
        when (mode) {
            Mode.NOTE -> {
                try { note?.intent?.send() } catch (e: Exception) {}
                h.removeCallbacks(noteEnd)
                note = null
                render()
            }
            Mode.COMPACT -> {
                expanded = true
                bump()
                render()
            }
            Mode.EXPANDED -> {
                expanded = false
                h.removeCallbacks(collapse)
                render()
            }
            else -> {}
        }
    }

    private fun bump() {
        h.removeCallbacks(collapse)
        h.postDelayed(collapse, 8000)
    }

    private fun render() {
        val v = island ?: return
        val target = when {
            note != null -> Mode.NOTE
            mediaShown && media != null -> if (expanded) Mode.EXPANDED else Mode.COMPACT
            else -> Mode.HIDDEN
        }
        mode = target
        v.setMode(target)
        h.removeCallbacks(ticker)
        if (target == Mode.EXPANDED) h.post(ticker)
    }
}

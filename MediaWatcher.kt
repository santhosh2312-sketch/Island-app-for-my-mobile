package com.santhosh.island

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

data class MediaInfo(
    val pkg: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val appIcon: Drawable?,
    val playing: Boolean,
    val positionMs: Long,
    val updateTime: Long,
    val speed: Float,
    val durationMs: Long,
    val accent: Int
) {
    fun positionNow(): Long {
        if (!playing) return positionMs
        val delta = SystemClock.elapsedRealtime() - updateTime
        val p = positionMs + (delta * speed).toLong()
        return if (durationMs > 0) p.coerceIn(0L, durationMs) else max(0L, p)
    }
}

/**
 * Watches every active media session on the phone (music apps, YouTube, Chrome video, etc.).
 * Needs Notification Access to be granted; retries every 4s until it is.
 */
class MediaWatcher(private val ctx: Context, private val onChange: (MediaInfo?) -> Unit) {

    private val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val cn = ComponentName(ctx, IslandNotificationListener::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val bound = ArrayList<Pair<MediaController, MediaController.Callback>>()
    private var current: MediaController? = null
    private var listening = false
    private var stopped = false

    private val sessionListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> rebind(list ?: emptyList()) }

    fun start() {
        stopped = false
        attempt()
    }

    fun stop() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        unbindAll()
        if (listening) {
            try { msm.removeOnActiveSessionsChangedListener(sessionListener) } catch (e: Exception) {}
            listening = false
        }
    }

    private fun attempt() {
        if (stopped) return
        try {
            val list = msm.getActiveSessions(cn)
            if (!listening) {
                msm.addOnActiveSessionsChangedListener(sessionListener, cn, handler)
                listening = true
            }
            rebind(list)
        } catch (e: Exception) {
            // Notification access not granted yet -> try again shortly
            handler.postDelayed({ attempt() }, 4000)
        }
    }

    private fun unbindAll() {
        for ((c, cb) in bound) {
            try { c.unregisterCallback(cb) } catch (e: Exception) {}
        }
        bound.clear()
    }

    private fun rebind(list: List<MediaController>) {
        unbindAll()
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
                override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
                override fun onSessionDestroyed() = refresh()
            }
            try {
                c.registerCallback(cb, handler)
                bound.add(Pair(c, cb))
            } catch (e: Exception) {}
        }
        refresh()
    }

    private fun isPlaying(c: MediaController): Boolean {
        val s = c.playbackState?.state
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
    }

    private fun refresh() {
        val list = bound.map { it.first }
        val c = list.firstOrNull { isPlaying(it) }
            ?: list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
        current = c
        onChange(c?.let { build(it) })
    }

    private fun first(vararg s: String?): String = s.firstOrNull { !it.isNullOrBlank() }.orEmpty()

    private fun build(c: MediaController): MediaInfo {
        val md = c.metadata
        val ps = c.playbackState
        val title = first(
            md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        )
        val artist = first(
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            md?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
        )
        val art: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        var icon: Drawable? = null
        try { icon = ctx.packageManager.getApplicationIcon(c.packageName) } catch (e: Exception) {}
        val pos = ps?.position ?: 0L
        return MediaInfo(
            pkg = c.packageName,
            title = title,
            artist = artist,
            art = art,
            appIcon = icon,
            playing = isPlaying(c),
            positionMs = if (pos < 0) 0L else pos,
            updateTime = ps?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = ps?.playbackSpeed ?: 1f,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            accent = accentOf(art)
        )
    }

    private fun accentOf(bmp: Bitmap?): Int {
        if (bmp == null) return Color.WHITE
        return try {
            val px = Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0)
            val hsv = FloatArray(3)
            Color.colorToHSV(px, hsv)
            hsv[1] = min(1f, hsv[1] * 1.1f)
            hsv[2] = max(hsv[2], 0.8f)
            Color.HSVToColor(hsv)
        } catch (e: Exception) {
            Color.WHITE
        }
    }

    fun togglePlay() {
        val c = current ?: return
        if (isPlaying(c)) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() { current?.transportControls?.skipToNext() }
    fun prev() { current?.transportControls?.skipToPrevious() }
}

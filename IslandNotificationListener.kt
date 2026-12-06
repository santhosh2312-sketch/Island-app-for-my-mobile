package com.santhosh.island

import android.app.Notification
import android.app.NotificationManager
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Receives every notification on the phone and forwards the useful ones to the island.
 * Granting Notification Access to this service also lets MediaWatcher read media sessions.
 */
class IslandNotificationListener : NotificationListenerService() {

    private var lastKey = ""
    private var lastText = ""
    private var lastTime = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            handle(sbn)
        } catch (e: Exception) {
        }
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return

        val f = n.flags
        if ((f and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((f and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((f and Notification.FLAG_FOREGROUND_SERVICE) != 0) return

        when (n.category) {
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_STATUS -> return
        }

        val ex = n.extras
        if (ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return // music/video controls

        // Skip silent / low-importance notifications
        try {
            val r = NotificationListenerService.Ranking()
            if (currentRanking.getRanking(sbn.key, r) && r.importance < NotificationManager.IMPORTANCE_DEFAULT) return
        } catch (e: Exception) {
        }

        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val now = SystemClock.elapsedRealtime()
        if (sbn.key == lastKey && text == lastText && now - lastTime < 3000) return
        lastKey = sbn.key
        lastText = text
        lastTime = now

        val pm = packageManager
        val appName = try {
            pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) {
            sbn.packageName
        }

        var icon: Drawable? = null
        try { icon = n.getLargeIcon()?.loadDrawable(this) } catch (e: Exception) {}
        if (icon == null) {
            try { icon = pm.getApplicationIcon(sbn.packageName) } catch (e: Exception) {}
        }

        Hub.post(NoteInfo(appName, title, text, icon, n.contentIntent))
    }
}

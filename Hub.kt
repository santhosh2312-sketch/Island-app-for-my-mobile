package com.santhosh.island

import android.app.PendingIntent
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper

data class NoteInfo(
    val appName: String,
    val title: String,
    val text: String,
    val icon: Drawable?,
    val intent: PendingIntent?
)

/** Tiny bridge so the notification listener can talk to the overlay service (same process). */
object Hub {
    var onNotification: ((NoteInfo) -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    fun post(n: NoteInfo) {
        main.post { onNotification?.invoke(n) }
    }
}

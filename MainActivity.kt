package com.santhosh.island

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/** Setup screen: grant the permissions, start/stop the island, tune its position. */
class MainActivity : Activity() {

    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("island", MODE_PRIVATE) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFF111111.toInt())
            addView(root)
        }
        setContentView(scroll)

        text(root, "Dynamic Island", 26f, bold = true)
        status = text(root, "", 15f)
        status.setPadding(0, dp(10), 0, dp(14))

        button(root, "1. Allow display over other apps") {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        button(root, "2. Allow notification access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button(root, "3. Turn off battery restrictions") {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            } catch (e: Exception) {
                openAppInfo()
            }
        }
        button(root, "4. Xiaomi: enable Autostart") {
            try {
                startActivity(
                    Intent().setComponent(
                        ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"
                        )
                    )
                )
            } catch (e: Exception) {
                openAppInfo()
            }
        }
        button(root, "5. App info (Other permissions > pop-ups while in background)") { openAppInfo() }

        text(root, "", 8f)
        button(root, "START ISLAND") {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Allow display over other apps first (step 1)", Toast.LENGTH_LONG).show()
            } else {
                startForegroundService(Intent(this, IslandService::class.java))
            }
        }
        button(root, "Stop island") { stopService(Intent(this, IslandService::class.java)) }
        button(root, "Test notification card") {
            val cb = Hub.onNotification
            if (cb == null) {
                Toast.makeText(this, "Start the island first", Toast.LENGTH_SHORT).show()
            } else {
                val icon = try { packageManager.getApplicationIcon(packageName) } catch (e: Exception) { null }
                cb(NoteInfo("Dynamic Island", "Dynamic Island", "Notifications will pop up like this", icon, null))
            }
        }

        val posLabel = text(root, "", 14f)
        posLabel.setPadding(0, dp(18), 0, 0)
        val bar = SeekBar(this).apply {
            max = 40
            progress = prefs.getInt("topDp", 2)
        }
        fun showPos(p: Int) { posLabel.text = "Vertical position from top: $p dp (slide until the pill wraps your camera)" }
        showPos(bar.progress)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                showPos(p)
                prefs.edit().putInt("topDp", p).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        root.addView(bar)
    }

    override fun onResume() {
        super.onResume()
        val overlay = Settings.canDrawOverlays(this)
        val listener = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        val battery = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(packageName)
        fun t(b: Boolean) = if (b) "✔" else "✘"
        status.text = "${t(overlay)}  Display over other apps\n" +
                "${t(listener)}  Notification & media access\n" +
                "${t(battery)}  Battery unrestricted"
    }

    private fun openAppInfo() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
    }

    private fun text(parent: LinearLayout, s: String, size: Float, bold: Boolean = false): TextView {
        val tv = TextView(this).apply {
            text = s
            textSize = size
            setTextColor(0xFFFFFFFF.toInt())
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        parent.addView(tv)
        return tv
    }

    private fun button(parent: LinearLayout, label: String, onClick: (View) -> Unit) {
        val b = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener(onClick)
        }
        parent.addView(
            b,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        )
    }
}

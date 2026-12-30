package com.noor.noor

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

fun Context.prefs() = getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)

fun Context.activePrayer(): Long? {
    val p = prefs()
    val now = System.currentTimeMillis()
    if (now < p.getLong("flutter.snooze", 0)) return null
    val length = p.getLong("flutter.minutes", 20) * 60000
    val done = p.getLong("flutter.done", 0)
    return p.getString("flutter.times", "")!!.split(",").mapNotNull { it.toLongOrNull() }
        .firstOrNull { now >= it && now < it + length && it != done }
}

class LockService : AccessibilityService() {
    private var current = ""
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { check(); handler.postDelayed(this, 10000) }
    }

    override fun onServiceConnected() { handler.post(tick) }
    override fun onInterrupt() {}
    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val name = e.packageName?.toString() ?: return
        if (name == "com.android.systemui" || name.contains("inputmethod")) return
        current = name
        check()
    }

    private fun check() {
        if (current.isEmpty() || activePrayer() == null) return
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val dialer = (getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        val safe = setOf(packageName, home, dialer, "com.android.settings", "com.android.phone", "com.android.server.telecom", "com.android.emergency") +
            prefs().getString("flutter.white", "")!!.split(",")
        if (current !in safe) startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

class LockActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.rgb(8, 45, 48))
        }
        box.addView(TextView(this).apply {
            text = "حان وقت الصلاة 🕌"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        })
        fun button(label: String, action: () -> Unit) = box.addView(Button(this).apply {
            text = label
            textSize = 20f
            setOnClickListener { action(); finish() }
        })
        button("والله صليت") { activePrayer()?.let { prefs().edit().putLong("flutter.done", it).apply() } }
        button("اللهم ذكرني (بعد ٥ دقائق)") { prefs().edit().putLong("flutter.snooze", System.currentTimeMillis() + 300000).apply() }
        setContentView(box)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}
}

package com.fakkir.app

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import java.text.SimpleDateFormat
import java.util.*

private val whatsapp = setOf("com.whatsapp", "com.whatsapp.w4b")

class LockService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { check(); FocusService.instance?.sync(); handler.postDelayed(this, 20_000) }
    }

    override fun onServiceConnected() { handler.removeCallbacks(tick); handler.post(tick) }
    override fun onInterrupt() {}
    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }

    private fun check() {
        val now = System.currentTimeMillis()
        val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        prayers().firstOrNull { now - it.second.time in 0 until 30 * 60_000 }?.let { (name, time) ->
            if (prefs.getString("last", "") != day + name) {
                prefs.edit().putString("last", day + name).putString("prayer", name)
                    .putLong("lockUntil", time.time + 30 * 60_000).apply()
                startFocus()
                notify(1, "حان وقت صلاة $name", "قم إلى صلاتك")
                if (getSystemService(AudioManager::class.java).mode == AudioManager.MODE_NORMAL) showLock()
            }
        }
        if (prefs.getBoolean("remind", true) && now - prefs.getLong("reminded", 0) > 60 * 60_000) {
            prefs.edit().putLong("reminded", now).apply()
            notify(2, "اللهم ذكّرني", "اللهم أعني على ذكرك وشكرك وحسن عبادتك")
        }
    }

    private fun notify(id: Int, title: String, text: String) {
        val m = getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("main", "التنبيهات", NotificationManager.IMPORTANCE_DEFAULT))
        m.notify(id, Notification.Builder(this, "main").setSmallIcon(R.drawable.icon)
            .setContentTitle(title).setContentText(text).setAutoCancel(true).build())
    }

    private fun showLock() = startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** الهاتف والطوارئ ولوحة المفاتيح لا تُقفل أبدًا. */
    private fun allowed(pkg: String): Boolean {
        val ime = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
        return pkg == packageName || pkg == ime ||
            pkg == getSystemService(TelecomManager::class.java).defaultDialerPackage ||
            pkg in setOf("android", "com.android.systemui", "com.android.phone", "com.android.server.telecom",
                "com.android.incallui", "com.samsung.android.incallui", "com.android.emergency",
                "com.google.android.apps.safetyhub", "com.sec.android.app.safetyassurance")
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (locked() && !allowed(pkg)) showLock()
        else if (focused() && pkg in whatsapp) startActivity(
            Intent(this, MainActivity::class.java).putExtra("mushaf", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** يؤجل الإشعارات دقيقةً بدقيقة أثناء التركيز، فتعود تلقائيًا بعده. لا يقرأ الرسائل ولا يخزنها. */
class FocusService : NotificationListenerService() {
    companion object { var instance: FocusService? = null }

    override fun onListenerConnected() { instance = this; sync() }
    override fun onListenerDisconnected() { instance = null }

    fun sync() {
        if (focused()) {
            if (currentInterruptionFilter == INTERRUPTION_FILTER_ALL) {
                requestInterruptionFilter(INTERRUPTION_FILTER_PRIORITY)
                prefs.edit().putBoolean("dnd", true).apply()
            }
            activeNotifications?.forEach { hide(it) }
        } else if (prefs.getBoolean("dnd", false)) {
            requestInterruptionFilter(INTERRUPTION_FILTER_ALL)
            prefs.edit().putBoolean("dnd", false).apply()
        }
    }

    private fun hide(n: StatusBarNotification) {
        val keep = n.packageName == packageName || n.isOngoing ||
            n.notification.category in listOf(Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM)
        if (!keep) snoozeNotification(n.key, 60_000)
    }

    override fun onNotificationPosted(n: StatusBarNotification) { if (focused()) hide(n) }
}

package com.fakkir.app

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.RecognizerIntent
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager

val whatsapp = setOf("com.whatsapp", "com.whatsapp.w4b")

class GuardService : AccessibilityService() {
    companion object { var listening = false }
    private var last = ""
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (!Focus.active(this@GuardService)) Focus.stop(this@GuardService)
            check()
            handler.postDelayed(this, 10_000)
        }
    }

    override fun onServiceConnected() { handler.post(tick); Alarms.schedule(this) }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        val keyboards = getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }
        if (pkg == "com.android.systemui" || pkg in keyboards) return
        last = pkg
        check()
    }

    private fun check() {
        if (last.isEmpty() || last == packageName) return
        val safe = setOf("android", "com.android.phone", "com.android.server.telecom", "com.android.incallui",
            "com.samsung.android.incallui", "com.android.emergency", "com.google.android.deskclock",
            getSystemService(TelecomManager::class.java).defaultDialerPackage)
        if (last in safe) return
        if (listening && packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0)
                .any { it.activityInfo.packageName == last }) return
        if (Prayers.locked(this) != null)
            startActivity(Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else if (Focus.active(this) && last in whatsapp)
            startActivity(Intent(this, MainActivity::class.java).putExtra("mushaf", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    override fun onInterrupt() {}
    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }
}

class QuietService : NotificationListenerService() {
    companion object { var instance: QuietService? = null }
    override fun onListenerConnected() { instance = this; hideAll() }
    override fun onListenerDisconnected() { instance = null }
    fun hideAll() { activeNotifications?.forEach { hide(it) } }

    private fun hide(n: StatusBarNotification) {
        if (!Focus.active(this) || n.packageName !in whatsapp || n.isOngoing ||
            n.notification.category == Notification.CATEGORY_CALL) return
        cancelNotification(n.key)
        if (n.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0)
            prefs().edit().putInt("hidden", prefs().getInt("hidden", 0) + 1).apply()
    }
    override fun onNotificationPosted(n: StatusBarNotification) = hide(n)
}

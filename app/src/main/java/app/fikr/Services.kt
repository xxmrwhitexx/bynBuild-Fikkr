package app.fikr
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*

class LockService : AccessibilityService() {
    private var view: View? = null
    private val wm get() = getSystemService(WindowManager::class.java)

    private fun safe(p: String): Boolean {
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        val dialer = getSystemService(TelecomManager::class.java).defaultDialerPackage
        val settings = packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName
        return p == home || p == dialer || p == settings || p == Telephony.Sms.getDefaultSmsPackage(this) ||
            p == "com.google.android.apps.maps" || p in store.getStringSet("white", emptySet())!!
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val p = e.packageName?.toString() ?: return
        if (p == packageName || p == "com.android.systemui") return
        if (packageManager.getLaunchIntentForPackage(p) == null) return
        val key = activePrayer(this)
        if (!store.getBoolean("lock", false) || key == null || store.getString("done", "") == key ||
            System.currentTimeMillis() < store.getLong("snooze", 0) || safe(p)) hide() else show(key)
    }

    private fun show(key: String) {
        if (view != null) return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F20B2E22")); setPadding(64, 64, 64, 64)
        }
        box.addView(TextView(this).apply { text = "حان وقت صلاة ${names[key.substringAfterLast('-').toInt()]}"; textSize = 28f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
        fun button(t: String, run: () -> Unit) = box.addView(Button(this).apply { text = t; setOnClickListener { run(); hide() } })
        button("والله صليت") { store.edit().putString("done", key).apply() }
        button("اللهم ذكّرني (بعد ٥ دقائق)") {
            store.edit().putLong("snooze", System.currentTimeMillis() + 300_000).apply()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        wm.addView(box, WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT))
        view = box
    }

    private fun hide() { view?.let { wm.removeView(it) }; view = null }
    override fun onInterrupt() = hide()
    override fun onDestroy() { hide(); super.onDestroy() }
}

/** وضع التركيز: يؤجل إشعارات واتساب وقت الصلاة دون حذفها */
class FocusService : NotificationListenerService() {
    override fun onNotificationPosted(n: StatusBarNotification) {
        if (store.getBoolean("focus", false) && n.packageName.startsWith("com.whatsapp") && !n.isOngoing && activePrayer(this) != null)
            snoozeNotification(n.key, 30 * 60_000L)
    }
}

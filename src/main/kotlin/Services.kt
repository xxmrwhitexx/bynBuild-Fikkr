package app.fikr
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.os.*
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*

class LockService : AccessibilityService() {
    private var view: View? = null
    private var current = ""
    private var snooze = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { check(); handler.postDelayed(this, 15_000) } }
    override fun onServiceConnected() { handler.post(tick) }
    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        // Ignore keyboard, system UI and our own overlay
        if (pkg == packageName && e.className?.endsWith("MainActivity") != true) return
        if (packageManager.getLaunchIntentForPackage(pkg) == null && pkg != home()) return
        current = pkg; check()
    }
    private fun resolve(i: Intent) = packageManager.resolveActivity(i, 0)?.activityInfo?.packageName
    private fun home() = resolve(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
    private fun safe(p: String) = p == packageName || p == home() || p == resolve(Intent(Intent.ACTION_DIAL)) ||
        p == "com.android.settings" || p == "com.google.android.apps.maps" ||
        p in prefs().getStringSet("white", emptySet())!!
    private fun check() {
        val id = activePrayer()
        if (id == null || current.isEmpty() || safe(current) || System.currentTimeMillis() < snooze) hide() else show(id)
    }
    private fun show(id: String) {
        if (view != null) return
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(8, 45, 34)); setPadding(60, 60, 60, 60); layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        box.addView(TextView(this).apply {
            text = "حان وقت صلاة ${NAMES[id.substringAfterLast('-').toInt()]}"; textSize = 26f
            setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, 0, 0, 60)
        })
        fun button(t: String, f: () -> Unit) = box.addView(Button(this).apply { text = t; setOnClickListener { f() } })
        button("والله صليت") { prefs().edit().putString("done", id).apply(); hide() }
        button("اللهم ذكّرني (بعد 5 دقائق)") { snooze = System.currentTimeMillis() + 300_000; hide() }
        button("الاتصال والطوارئ") {
            hide(); startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        getSystemService(WindowManager::class.java).addView(box, WindowManager.LayoutParams(-1, -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, 0, -3))
        view = box
    }
    private fun hide() { view?.let { getSystemService(WindowManager::class.java).removeView(it) }; view = null }
    override fun onInterrupt() {}
    override fun onDestroy() { handler.removeCallbacks(tick); hide(); super.onDestroy() }
}

/** Hides WhatsApp notifications until the prayer window ends. */
class Quiet : NotificationListenerService() {
    override fun onNotificationPosted(n: StatusBarNotification) {
        if (n.packageName.startsWith("com.whatsapp") && !n.isOngoing && activePrayer() != null)
            snoozeNotification(n.key, prefs().getInt("mins", 20) * 60_000L)
    }
}

package com.fakkir.app

import android.app.*
import android.content.*
import com.batoulapps.adhan.*
import com.batoulapps.adhan.data.DateComponents
import org.json.JSONObject
import java.util.Date

fun Context.prefs() = getSharedPreferences("fakkir", Context.MODE_PRIVATE)

data class Prayer(val name: String, val time: Long)

object Prayers {
    val methods = listOf("UMM_AL_QURA" to "أم القرى", "EGYPTIAN" to "المصرية", "MUSLIM_WORLD_LEAGUE" to "رابطة العالم الإسلامي",
        "KARACHI" to "كراتشي", "DUBAI" to "دبي", "KUWAIT" to "الكويت", "QATAR" to "قطر", "NORTH_AMERICA" to "أمريكا الشمالية")

    fun hasLocation(c: Context) = c.prefs().contains("lat")

    fun day(c: Context, offset: Int): List<Prayer> {
        if (!hasLocation(c)) return emptyList()
        val p = c.prefs()
        val t = PrayerTimes(
            Coordinates(p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble()),
            DateComponents.from(Date(System.currentTimeMillis() + offset * 86_400_000L)),
            CalculationMethod.valueOf(p.getString("method", "UMM_AL_QURA")!!).parameters
        )
        return listOf("الفجر" to t.fajr, "الظهر" to t.dhuhr, "العصر" to t.asr, "المغرب" to t.maghrib, "العشاء" to t.isha)
            .mapNotNull { (n, d) -> d?.let { Prayer(n, it.time) } }
    }

    fun locked(c: Context): Prayer? {
        if (!c.prefs().getBoolean("lock", true)) return null
        val now = System.currentTimeMillis()
        val length = c.prefs().getInt("minutes", 20) * 60_000L
        val prayer = (day(c, -1) + day(c, 0)).lastOrNull { now >= it.time && now < it.time + length }
        return prayer?.takeIf { c.prefs().getLong("done", 0) != it.time }
    }
}

object Alarms {
    fun schedule(c: Context) {
        val now = System.currentTimeMillis() + 2000
        val next = (0..2).flatMap { Prayers.day(c, it) }
            .flatMap { listOf(Triple(it.time - 600_000, it.name, true), Triple(it.time, it.name, false)) }
            .filter { it.first > now }.minByOrNull { it.first } ?: return
        val pi = PendingIntent.getBroadcast(c, 1, Intent(c, AlarmReceiver::class.java).setAction("prayer")
            .putExtra("name", next.second).putExtra("pre", next.third),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = c.getSystemService(AlarmManager::class.java)
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.first, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.first, pi)
    }

    fun notify(c: Context, id: Int, title: String, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("prayer", "الصلاة والورد", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).putExtra("mushaf", true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(id, Notification.Builder(c, "prayer").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true).build())
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == "prayer") {
            val name = i.getStringExtra("name")
            if (i.getBooleanExtra("pre", false)) Alarms.notify(c, 1, "اللهم ذكّرني", "بقي نحو عشر دقائق على صلاة $name")
            else Alarms.notify(c, 2, "حان وقت صلاة $name", "صلِّ ثم افتح المصحف لوردك")
        }
        Alarms.schedule(c)
    }
}

object Focus {
    fun active(c: Context) = System.currentTimeMillis() < c.prefs().getLong("focus", 0)

    fun start(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val e = c.prefs().edit().putLong("focus", System.currentTimeMillis() + 7_200_000)
        if (nm.isNotificationPolicyAccessGranted) {
            if (!c.prefs().contains("dnd")) e.putInt("dnd", nm.currentInterruptionFilter)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }
        e.apply()
        QuietService.instance?.hideAll()
    }

    fun stop(c: Context) {
        val p = c.prefs()
        if (!p.contains("focus")) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (p.contains("dnd") && nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(p.getInt("dnd", 1))
        val hidden = p.getInt("hidden", 0)
        p.edit().remove("focus").remove("dnd").remove("hidden").apply()
        if (hidden > 0) Alarms.notify(c, 3, "انتهى وضع التركيز", "أُخفي $hidden من إشعارات واتساب، ورسائلك داخل التطبيق")
    }
}

class Surah(val name: String, val ayahs: List<String>)

object Quran {
    private var cache: List<Surah>? = null

    @Synchronized
    fun load(c: Context): List<Surah> = cache ?: run {
        val s = JSONObject(c.assets.open("quran.json").bufferedReader().use { it.readText() })
            .getJSONObject("data").getJSONArray("surahs")
        List(s.length()) { i ->
            val o = s.getJSONObject(i)
            val a = o.getJSONArray("ayahs")
            Surah(o.getString("name"), List(a.length()) { a.getJSONObject(it).getString("text").trim() })
        }.also { cache = it }
    }

    private fun normalize(s: String) = s.replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
        .replace('ؤ', 'و').replace('ئ', 'ي').replace(Regex("[^ء-ي]"), "")

    fun similarity(x: String, y: String): Float {
        val a = normalize(x)
        val b = normalize(y)
        if (a.isEmpty() || b.isEmpty()) return 0f
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return 1f - row[b.length].toFloat() / maxOf(a.length, b.length)
    }
}

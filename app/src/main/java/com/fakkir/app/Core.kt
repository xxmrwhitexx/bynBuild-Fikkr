package com.fakkir.app

import android.content.Context
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date

val Context.prefs get() = getSharedPreferences("fakkir", Context.MODE_PRIVATE)
fun Context.locked() = System.currentTimeMillis() < prefs.getLong("lockUntil", 0)
fun Context.focused() = System.currentTimeMillis() < prefs.getLong("focusUntil", 0)
fun Context.unlock() = prefs.edit().putLong("lockUntil", 0).apply()
fun Context.startFocus() = prefs.edit().putLong("focusUntil", System.currentTimeMillis() + 60 * 60_000).apply()
fun Context.endFocus() { prefs.edit().putLong("focusUntil", 0).apply(); FocusService.instance?.sync() }

val methods = listOf(
    CalculationMethod.UMM_AL_QURA to "أم القرى",
    CalculationMethod.EGYPTIAN to "الهيئة المصرية",
    CalculationMethod.MUSLIM_WORLD_LEAGUE to "رابطة العالم الإسلامي"
)

fun Context.prayers(): List<Pair<String, Date>> {
    if (!prefs.contains("lat")) return emptyList()
    val t = PrayerTimes(
        Coordinates(prefs.getFloat("lat", 0f).toDouble(), prefs.getFloat("lon", 0f).toDouble()),
        DateComponents.from(Date()), methods[prefs.getInt("method", 0)].first.parameters
    )
    return listOf("الفجر" to t.fajr, "الظهر" to t.dhuhr, "العصر" to t.asr, "المغرب" to t.maghrib, "العشاء" to t.isha)
}

/** يعيد البيانات من الذاكرة، أو يحمّلها مرة واحدة. */
fun Context.api(path: String): JSONObject {
    val file = File(filesDir, path.replace('/', '_') + ".json")
    if (file.exists()) return JSONObject(file.readText())
    val c = URL("https://api.alquran.cloud/v1/$path").openConnection() as HttpURLConnection
    c.connectTimeout = 10_000; c.readTimeout = 15_000
    val text = c.inputStream.bufferedReader().use { it.readText() }
    return JSONObject(text).also { file.writeText(text) }
}

val fatiha = listOf(
    "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ", "الرَّحْمَٰنِ الرَّحِيمِ", "مَالِكِ يَوْمِ الدِّينِ",
    "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "اهْدِنَا الصِّرَاطَ الْمُسْتَقِيمَ",
    "صِرَاطَ الَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ الْمَغْضُوبِ عَلَيْهِمْ وَلَا الضَّالِّينَ"
)

private fun clean(s: String) = s.replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
    .filter { it in 'ء'..'ي' }

/** تطابق 80% فأكثر، لتسامح اختلاف الإملاء والتعرف الصوتي. */
fun matches(said: String, ayah: String): Boolean {
    val a = clean(said); val b = clean(ayah)
    var row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val next = IntArray(b.length + 1); next[0] = i
        for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        row = next
    }
    return b.isNotEmpty() && 1f - row[b.length].toFloat() / maxOf(a.length, b.length) >= 0.8f
}

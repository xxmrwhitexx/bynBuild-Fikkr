package app.fikr
import android.content.Context
import java.time.LocalDate
import kotlin.math.*

val NAMES = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")
fun Context.prefs() = getSharedPreferences("fikr", Context.MODE_PRIVATE)
fun Context.lat() = prefs().getFloat("lat", 30.0444f).toDouble()
fun Context.lng() = prefs().getFloat("lng", 31.2357f).toDouble()

private fun r(d: Double) = Math.toRadians(d)
/** Egyptian method: Fajr 19.5°, Isha 17.5°. Returns epoch millis. */
fun times(date: LocalDate, lat: Double, lng: Double): List<Long> {
    val d = date.toEpochDay() - 10957.0 - lng / 360
    val g = r(357.529 + 0.98560028 * d)
    val q = (280.459 + 0.98564736 * d).mod(360.0)
    val l = r(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
    val e = r(23.439 - 0.00000036 * d)
    val ra = Math.toDegrees(atan2(cos(e) * sin(l), cos(l))).mod(360.0)
    val eqt = ((q - ra + 180).mod(360.0) - 180) / 15
    val dec = asin(sin(e) * sin(l))
    val noon = 12 - lng / 15 - eqt
    fun h(a: Double) = Math.toDegrees(acos(((-sin(r(a)) - sin(r(lat)) * sin(dec)) / (cos(r(lat)) * cos(dec))).coerceIn(-1.0, 1.0))) / 15
    val asr = Math.toDegrees(atan(1 / (1 + tan(abs(r(lat) - dec)))))
    return listOf(noon - h(19.5), noon - h(0.833), noon, noon + h(-asr), noon + h(0.833), noon + h(17.5))
        .map { date.toEpochDay() * 86_400_000 + (it * 3_600_000).toLong() }
}

fun qibla(lat: Double, lng: Double): Int {
    val dl = r(39.8262 - lng)
    return Math.toDegrees(atan2(sin(dl), cos(r(lat)) * tan(r(21.4225)) - sin(r(lat)) * cos(dl))).mod(360.0).roundToInt()
}

/** Id of the prayer whose lock window is active now, or null. */
fun Context.activePrayer(): String? {
    val p = prefs(); val now = System.currentTimeMillis()
    val window = p.getInt("mins", 20) * 60_000L
    for (date in listOf(LocalDate.now(), LocalDate.now().minusDays(1))) {
        times(date, lat(), lng()).forEachIndexed { i, t ->
            val id = "$date-$i"
            if (i != 1 && now - t in 0 until window && p.getBoolean("on$i", true) && p.getString("done", "") != id) return id
        }
    }
    return null
}

private fun norm(s: String) = s.replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
    .replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي').lowercase().trim()
private val HOLY = ("الله اله رب الرحمن الرحيم الملك القدوس السلام المؤمن المهيمن العزيز الجبار المتكبر الخالق البارئ المصور الغفار القهار " +
    "الوهاب الرزاق الفتاح العليم القابض الباسط الخافض الرافع المعز المذل السميع البصير الحكم العدل اللطيف الخبير الحليم العظيم " +
    "الغفور الشكور العلي الكبير الحفيظ المقيت الحسيب الجليل الكريم الرقيب المجيب الواسع الحكيم الودود المجيد الباعث الشهيد الحق " +
    "الوكيل القوي المتين الولي الحميد المحصي المبدئ المعيد المحيي المميت الحي القيوم الواجد الماجد الواحد الأحد الصمد القادر " +
    "المقتدر المقدم المؤخر الأول الآخر الظاهر الباطن الوالي المتعالي البر التواب المنتقم العفو الرؤوف المقسط الجامع الغني " +
    "المغني المانع الضار النافع النور الهادي البديع الباقي الوارث الرشيد الصبور")
    .split(" ").map { norm(it).removePrefix("ال") }.toSet() + "الله"
fun forbidden(name: String): Boolean {
    val n = norm(name); val joined = n.filter { it.isLetter() }
    return "الله" in joined || "allah" in joined || "god" == joined ||
        n.split(Regex("[^\\p{L}]+")).any { it in HOLY || it.removePrefix("ال") in HOLY }
}

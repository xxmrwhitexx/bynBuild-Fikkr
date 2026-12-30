package app.fikr
import android.content.Context
import java.time.*
import kotlin.math.*

val Context.store get() = getSharedPreferences("fikr", Context.MODE_PRIVATE)
val names = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

/** مواقيت فلكية بطريقة الهيئة المصرية (19.5 / 17.5) */
fun times(c: Context, date: LocalDate): List<ZonedDateTime> {
    val lat = c.store.getFloat("lat", 30.0444f).toDouble()
    val lng = c.store.getFloat("lng", 31.2357f).toDouble()
    val d = date.toEpochDay() - 10957.5 - lng / 360
    fun rad(x: Double) = Math.toRadians(x)
    val g = rad(357.529 + 0.98560028 * d)
    val q = 280.459 + 0.98564736 * d
    val l = rad(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
    val e = rad(23.439 - 0.00000036 * d)
    val ra = Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15
    val dec = asin(sin(e) * sin(l))
    var eq = (q / 15 - ra).mod(24.0); if (eq > 12) eq -= 24
    val noonUtc = 12 - eq - lng / 15
    fun arc(alt: Double) = Math.toDegrees(acos(((sin(rad(alt)) - sin(dec) * sin(rad(lat))) / (cos(dec) * cos(rad(lat)))).coerceIn(-1.0, 1.0))) / 15
    val asr = Math.toDegrees(atan(1 / (1 + tan(abs(rad(lat) - dec)))))
    val start = date.atStartOfDay(ZoneOffset.UTC)
    return listOf(noonUtc - arc(-19.5), noonUtc - arc(-0.833), noonUtc, noonUtc + arc(asr), noonUtc + arc(-0.833), noonUtc + arc(-17.5))
        .map { start.plusSeconds((it * 3600).toLong()).withZoneSameInstant(ZoneId.systemDefault()) }
}

/** مفتاح الصلاة إذا كنا خلال 30 دقيقة من دخول وقتها */
fun activePrayer(c: Context): String? {
    val now = ZonedDateTime.now()
    val day = now.toLocalDate()
    val t = times(c, day)
    val i = t.indices.firstOrNull { it != 1 && !now.isBefore(t[it]) && now.isBefore(t[it].plusMinutes(30)) } ?: return null
    return "$day-$i"
}

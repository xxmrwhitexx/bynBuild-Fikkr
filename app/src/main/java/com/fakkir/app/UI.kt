package com.fakkir.app

import android.Manifest
import android.app.NotificationManager
import android.content.*
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

val gold = Color(0xFFE3C98C)

@Composable
fun Frame(content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(darkColorScheme(primary = gold, onPrimary = Color(0xFF10302E))) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalContentColor provides Color(0xFFF1F5F0)) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF071A24), Color(0xFF12433F), Color(0xFF1B2A45))))) {
                Column(Modifier.systemBarsPadding().imePadding().padding(16.dp).fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

@Composable
fun Glass(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().background(Color.White.copy(.09f), shape).border(1.dp, Color.White.copy(.2f), shape)
        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun Title(s: String) = Text(s, style = MaterialTheme.typography.headlineMedium, color = gold)

@Composable
fun rememberQuran(): List<Surah>? {
    val c = LocalContext.current
    return produceState<List<Surah>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { Quran.load(c) }.getOrDefault(emptyList()) }
    }.value
}

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf("home")
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (intent.getBooleanExtra("mushaf", false)) screen = "mushaf"
        setContent { Frame { if (screen == "home") Home() else Mushaf() } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (i.getBooleanExtra("mushaf", false)) screen = "mushaf" }
    override fun onResume() { super.onResume(); refresh++; Alarms.schedule(this); if (!Focus.active(this)) Focus.stop(this) }

    @Suppress("DEPRECATION", "MissingPermission")
    private fun locate(done: (String) -> Unit) {
        try {
            val lm = getSystemService(LocationManager::class.java)
            val providers = lm.getProviders(true)
            fun save(lat: Double, lon: Double) {
                prefs().edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()
                Alarms.schedule(this); refresh++; done("تم حفظ الموقع")
            }
            val known = providers.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
            if (known != null) return save(known.latitude, known.longitude)
            val p = providers.firstOrNull { it == LocationManager.NETWORK_PROVIDER }
                ?: return done("فعّل الموقع أو أدخل الإحداثيات يدويًا")
            done("جارٍ تحديد الموقع…")
            lm.requestSingleUpdate(p, { save(it.latitude, it.longitude) }, mainLooper)
        } catch (e: Exception) { done("تعذّر تحديد الموقع، أدخل الإحداثيات يدويًا") }
    }

    @Composable
    private fun ColumnScope.Home() {
        val tick = refresh
        var message by remember { mutableStateOf("") }
        var manual by remember { mutableStateOf("") }
        val location = rememberLauncherForActivityResult(RequestPermission()) {
            if (it) locate { m -> message = m } else message = "أدخل الإحداثيات يدويًا"
        }
        val notifications = rememberLauncherForActivityResult(RequestPermission()) { refresh++ }
        Title("فكر")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                key(tick) {
                    Glass {
                        val times = Prayers.day(this@MainActivity, 0)
                        if (times.isEmpty()) Text("حدّد موقعك لحساب مواقيت الصلاة")
                        times.forEach {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                Text(it.name); Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.time)))
                            }
                        }
                        Button({ location.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }) { Text("تحديد موقعي") }
                        OutlinedTextField(manual, { manual = it }, Modifier.fillMaxWidth(), label = { Text("أو: خط العرض, خط الطول") })
                        TextButton({
                            val v = manual.split(',', '،').mapNotNull { it.trim().toFloatOrNull() }
                            message = if (v.size == 2 && v[0] in -90f..90f && v[1] in -180f..180f) {
                                prefs().edit().putFloat("lat", v[0]).putFloat("lon", v[1]).apply()
                                Alarms.schedule(this@MainActivity); refresh++; "تم الحفظ"
                            } else "صيغة غير صحيحة، مثال: 24.71, 46.67"
                        }) { Text("حفظ الإحداثيات") }
                        if (message.isNotEmpty()) Text(message, color = gold)
                    }
                }
            }
            item { Button({ screen = "mushaf" }, Modifier.fillMaxWidth().height(56.dp)) { Text("المصحف ووضع التركيز") } }
            item {
                key(tick) {
                    Glass {
                        var on by remember { mutableStateOf(prefs().getBoolean("lock", true)) }
                        var minutes by remember { mutableIntStateOf(prefs().getInt("minutes", 20)) }
                        val method = Prayers.methods.indexOfFirst { it.first == prefs().getString("method", "UMM_AL_QURA") }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text("قفل التطبيقات وقت الصلاة")
                            Switch(on, { on = it; prefs().edit().putBoolean("lock", it).apply() }, enabled = Prayers.locked(this@MainActivity) == null)
                        }
                        TextButton({
                            minutes = if (minutes >= 40) 10 else minutes + 5
                            prefs().edit().putInt("minutes", minutes).apply()
                        }) { Text("مدة القفل: $minutes دقيقة (اضغط للتغيير)") }
                        TextButton({
                            prefs().edit().putString("method", Prayers.methods[(method + 1) % Prayers.methods.size].first).apply()
                            Alarms.schedule(this@MainActivity); refresh++
                        }) { Text("طريقة الحساب: ${Prayers.methods[method].second}") }
                    }
                }
            }
            item {
                key(tick) {
                    Glass {
                        Text("الصلاحيات", color = gold)
                        fun enabled(k: String) = Settings.Secure.getString(contentResolver, k)?.contains("$packageName/") == true
                        @Composable fun permission(name: String, ok: Boolean, ask: () -> Unit) =
                            OutlinedButton(ask, Modifier.fillMaxWidth()) { Text(if (ok) "$name: مفعّلة" else "تفعيل $name") }
                        permission("خدمة إمكانية الوصول (القفل)", enabled("enabled_accessibility_services")) {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        permission("قراءة الإشعارات (إخفاء واتساب)", enabled("enabled_notification_listeners")) {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                        val nm = getSystemService(NotificationManager::class.java)
                        permission("عدم الإزعاج (كتم التنبيهات)", nm.isNotificationPolicyAccessGranted) {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        }
                        if (Build.VERSION.SDK_INT >= 33) permission("الإشعارات",
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        Text("إن كان التفعيل محظورًا: معلومات التطبيق ← القائمة ⋮ ← السماح بالإعدادات المحظورة",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.Mushaf() {
        val quran = rememberQuran() ?: return CircularProgressIndicator()
        var open by remember { mutableIntStateOf(if (Focus.active(this@MainActivity)) prefs().getInt("surah", 0) else -1) }
        BackHandler { if (open >= 0 && !Focus.active(this@MainActivity)) open = -1 else if (open < 0) screen = "home" }
        if (quran.isEmpty()) { Text("تعذّر تحميل المصحف، أعد بناء التطبيق"); return }
        if (open < 0) {
            Title("المصحف")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(quran) { i, s -> Glass(Modifier.clickable { open = i }) { Text("${i + 1}. ${s.name}") } }
            }
            return
        }
        val surah = quran[open]
        val start = remember(open) { prefs().getInt("ayah$open", 0).coerceIn(0, surah.ayahs.lastIndex) }
        val target = minOf(surah.ayahs.lastIndex, start + 9)
        val list = remember(open) { LazyListState(start) }
        var focus by remember { mutableStateOf(Focus.active(this@MainActivity)) }
        val reached by remember(open) { derivedStateOf { list.layoutInfo.visibleItemsInfo.any { it.index >= target } } }
        Title(surah.name)
        Text("ورد التركيز: من الآية ${start + 1} إلى ${target + 1}")
        LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(surah.ayahs) { i, a ->
                Glass { Text("$a ﴿${i + 1}﴾", Modifier.fillMaxWidth(), fontSize = 24.sp, lineHeight = 46.sp, textAlign = TextAlign.Center) }
            }
        }
        if (!focus) Button({
            prefs().edit().putInt("surah", open).apply()
            Focus.start(this@MainActivity); focus = true
        }, Modifier.fillMaxWidth()) { Text("ابدأ وضع التركيز") }
        else {
            Button({
                val next = if (target == surah.ayahs.lastIndex) 0 else target + 1
                prefs().edit().putInt("ayah$open", next).apply()
                Focus.stop(this@MainActivity); focus = false; open = -1
            }, Modifier.fillMaxWidth(), enabled = reached) { Text("أتممت الورد") }
            TextButton({ Focus.stop(this@MainActivity); focus = false }) { Text("إنهاء اضطراري") }
        }
    }
}

class LockActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent { Frame { Challenge() } }
    }
    override fun onResume() {
        super.onResume()
        GuardService.listening = false
        if (Prayers.locked(this) == null) finish() else refresh++
    }

    @Composable
    private fun ColumnScope.Challenge() {
        BackHandler {}
        val prayer = remember(refresh) { Prayers.locked(this@LockActivity) } ?: return
        val quran = rememberQuran() ?: return CircularProgressIndicator()
        val ref = remember { listOf(2 to 152, 94 to 5, 93 to 5, 55 to 60, 99 to 7, 103 to 3).random() }
        val ayah = quran.getOrNull(ref.first - 1)?.ayahs?.getOrNull(ref.second - 1)
        var typed by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        fun unlock() { prefs().edit().putLong("done", prayer.time).apply(); finish() }
        fun verify(text: String, needed: Float) {
            if (ayah != null && Quran.similarity(text, ayah) >= needed) unlock()
            else message = "لم تتطابق التلاوة، حاول مرة أخرى"
        }
        val speech = rememberLauncherForActivityResult(StartActivityForResult()) { r ->
            GuardService.listening = false
            val results = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            val best = results.maxByOrNull { Quran.similarity(it, ayah.orEmpty()) }
            if (best != null) verify(best, .8f) else message = "لم يُسمع صوت، يمكنك الكتابة"
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Title("حان وقت صلاة ${prayer.name}")
            Text("صلِّ أولًا، ثم اتلُ الآية أو اكتبها لفتح الهاتف")
            if (ayah == null) Button(::unlock) { Text("تعذّر تحميل المصحف، افتح القفل") }
            else {
                Glass { Text(ayah, Modifier.fillMaxWidth(), fontSize = 26.sp, lineHeight = 48.sp, textAlign = TextAlign.Center) }
                Button({
                    GuardService.listening = true
                    try {
                        speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA"))
                    } catch (e: ActivityNotFoundException) {
                        GuardService.listening = false
                        message = "التعرف الصوتي غير متوفر، اكتب الآية"
                    }
                }, Modifier.fillMaxWidth()) { Text("التلاوة بالصوت") }
                OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("أو اكتب الآية") })
                Button({ verify(typed, .9f) }, Modifier.fillMaxWidth()) { Text("تحقق") }
            }
            Text(message, color = gold)
            TextButton({ startActivity(Intent(Intent.ACTION_DIAL)) }) { Text("اتصال طارئ") }
        }
    }
}

package com.fakkir.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) =
    MaterialTheme(darkColorScheme(primary = Color(0xFFE8D9A8), onPrimary = Color(0xFF0B2B33))) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalContentColor provides Color.White) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF07182B), Color(0xFF0F4A4A), Color(0xFF0B2233))))) {
                Box(Modifier.size(320.dp).align(Alignment.TopEnd).background(Brush.radialGradient(listOf(Color(0x55E8D9A8), Color.Transparent))))
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }

@Composable
fun Glass(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().background(Color(0x1AFFFFFF), shape).border(1.dp, Color(0x40FFFFFF), shape).padding(16.dp),
        Arrangement.spacedBy(8.dp), content = content)
}

class MainActivity : ComponentActivity() {
    private var mushaf by mutableStateOf(false)
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        mushaf = intent.getBooleanExtra("mushaf", false)
        setContent {
            Screen {
                if (mushaf) { BackHandler { mushaf = false }; Mushaf { mushaf = false } }
                else key(resumes) { Home { mushaf = true } }
            }
        }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (i.getBooleanExtra("mushaf", false)) mushaf = true }
    override fun onResume() {
        super.onResume(); resumes++
        if (locked()) startActivity(Intent(this, LockActivity::class.java))
    }
}

@Composable
fun Home(openMushaf: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    val times = remember(version) { ctx.prayers() }
    fun locate() {
        val lm = ctx.getSystemService(LocationManager::class.java)
        val provider = lm.getProviders(true).let { p -> if ("network" in p) "network" else p.firstOrNull { it == "gps" } }
        if (provider == null) { status = "فعّل خدمة الموقع"; return }
        try {
            status = "جارٍ تحديد الموقع…"
            lm.requestSingleUpdate(provider, object : LocationListener {
                override fun onLocationChanged(it: android.location.Location) {
                    ctx.prefs.edit().putFloat("lat", it.latitude.toFloat()).putFloat("lon", it.longitude.toFloat()).apply()
                    status = ""; version++
                }
                @Deprecated("") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }, null)
        } catch (e: SecurityException) { status = "امنح إذن الموقع أولًا" }
    }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { locate() }
    Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Text("فكّر", fontSize = 36.sp, color = Color(0xFFE8D9A8))
        Glass {
            if (times.isEmpty()) Text("حدّد موقعك لحساب مواقيت الصلاة")
            times.forEach { (n, t) -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(n, fontSize = 20.sp); Text(SimpleDateFormat("h:mm a", Locale("ar")).format(t), fontSize = 20.sp)
            } }
            if (status.isNotEmpty()) Text(status)
            TextButton({ ctx.prefs.edit().putInt("method", (ctx.prefs.getInt("method", 0) + 1) % methods.size).apply(); version++ }) {
                Text("طريقة الحساب: " + methods[ctx.prefs.getInt("method", 0)].second)
            }
        }
        Button(openMushaf, Modifier.fillMaxWidth()) { Text("المصحف") }
        Glass {
            Text("الإعداد")
            OutlinedButton({ ask.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) }) { Text("١. الأذونات وتحديد الموقع") }
            val access = Settings.Secure.getString(ctx.contentResolver, "enabled_accessibility_services").orEmpty().contains(ctx.packageName + "/")
            val listen = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty().contains(ctx.packageName + "/")
            OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("٢. قفل التطبيقات " + if (access) "✅" else "❌") }
            OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("٣. كتم الإشعارات " + if (listen) "✅" else "❌") }
            var remind by remember { mutableStateOf(ctx.prefs.getBoolean("remind", true)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(remind, { remind = it; ctx.prefs.edit().putBoolean("remind", it).apply() })
                Text("  تذكير «اللهم ذكّرني» كل ساعة")
            }
        }
    }
}

@Composable
fun ColumnScope.Mushaf(close: () -> Unit) {
    val ctx = LocalContext.current
    var surah by remember { mutableIntStateOf(ctx.prefs.getInt("surah", 0)) }
    var names by remember { mutableStateOf(listOf<String>()) }
    var ayat by remember { mutableStateOf(listOf<String>()) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(surah, retry) {
        ayat = emptyList(); error = false
        try {
            withContext(Dispatchers.IO) {
                if (surah == 0) {
                    val d = ctx.api("surah").getJSONArray("data")
                    names = List(d.length()) { d.getJSONObject(it).getString("name") }
                } else {
                    val d = ctx.api("surah/$surah/quran-simple").getJSONObject("data").getJSONArray("ayahs")
                    ayat = List(d.length()) { d.getJSONObject(it).getString("text") }
                }
            }
        } catch (e: Exception) { error = true }
    }
    fun open(n: Int) { surah = n; ctx.prefs.edit().putInt("surah", n).apply() }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        TextButton(close) { Text("رجوع") }
        if (surah != 0) TextButton({ open(0) }) { Text("فهرس السور") }
        TextButton({ ctx.startFocus(); FocusService.instance?.sync() }) { Text("بدء التركيز") }
    }
    if (error) Button({ retry++ }) { Text("تعذّر التحميل، تحقق من الإنترنت وأعد المحاولة") }
    else if (if (surah == 0) names.isEmpty() else ayat.isEmpty()) CircularProgressIndicator()
    else if (surah == 0) LazyColumn(Modifier.weight(1f)) {
        itemsIndexed(names) { i, n -> Text("${i + 1}. $n", Modifier.fillMaxWidth().clickable { open(i + 1) }.padding(12.dp), fontSize = 22.sp) }
    } else key(surah) {
        val state = rememberLazyListState()
        LazyColumn(Modifier.weight(1f), state) {
            itemsIndexed(ayat) { i, a -> Text("$a ﴿${i + 1}﴾", Modifier.fillMaxWidth().padding(8.dp),
                fontSize = 26.sp, lineHeight = 48.sp, textAlign = TextAlign.Center) }
        }
        var done by remember { mutableStateOf(false) }
        if (state.layoutInfo.totalItemsCount > 0 && !state.canScrollForward) done = true
        Button({ ctx.endFocus(); close() }, Modifier.fillMaxWidth(), enabled = done) { Text("أنهيت القراءة") }
    }
}

private fun Context.challenge(): String {
    val s = prefs.getInt("surah", 0)
    return try {
        if (s == 0 || !java.io.File(filesDir, "surah_${s}_quran-simple.json").exists()) fatiha.random() else {
            val d = api("surah/$s/quran-simple").getJSONObject("data").getJSONArray("ayahs")
            (1 until d.length()).map { d.getJSONObject(it).getString("text") }.filter { it.length < 160 }.random()
        }
    } catch (e: Exception) { fatiha.random() }
}

class LockActivity : ComponentActivity() {
    private var recognizer: SpeechRecognizer? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent {
            var ayah by remember { mutableStateOf(challenge()) }
            var typed by remember { mutableStateOf("") }
            var message by remember { mutableStateOf("") }
            var emergency by remember { mutableStateOf(false) }
            fun verify(answers: List<String>) {
                if (answers.any { matches(it, ayah) }) {
                    unlock()
                    startActivity(Intent(this, MainActivity::class.java).putExtra("mushaf", true))
                    finish()
                } else message = "لم تتطابق، حاول مرة أخرى"
            }
            BackHandler {}
            Screen {
                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text("حان وقت صلاة " + prefs.getString("prayer", ""), fontSize = 26.sp)
                    Text("اللهم ذكّرني", color = Color(0xFFE8D9A8))
                    Glass {
                        Text(ayah, Modifier.fillMaxWidth(), fontSize = 26.sp, lineHeight = 46.sp, textAlign = TextAlign.Center)
                        TextButton({ ayah = challenge(); typed = "" }) { Text("آية أخرى") }
                    }
                    Button({ message = listen(::verify) { message = it } }) { Text("🎤 اتلُ الآية") }
                    OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("أو اكتبها") })
                    Button({ verify(listOf(typed)) }) { Text("تحقق") }
                    Text(message)
                    TextButton({ startActivity(Intent(Intent.ACTION_DIAL)) }) { Text("الاتصال") }
                    TextButton({ if (!emergency) emergency = true else { unlock(); endFocus(); finish() } }) {
                        Text(if (emergency) "اضغط مجددًا لتأكيد الخروج" else "خروج للطوارئ")
                    }
                }
            }
        }
    }

    private fun listen(result: (List<String>) -> Unit, say: (String) -> Unit): String {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            !SpeechRecognizer.isRecognitionAvailable(this)) return "الصوت غير متاح، اكتب الآية"
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(r: Bundle?) { result(r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()) }
                override fun onError(error: Int) { say("تعذّر سماعك، أعد المحاولة أو اكتب الآية") }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA"))
        }
        return "أستمع إليك…"
    }

    override fun onResume() { super.onResume(); if (!locked()) finish() }
    override fun onDestroy() { recognizer?.destroy(); super.onDestroy() }
}

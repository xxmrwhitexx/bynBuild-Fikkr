package app.fikr
import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

val amiri = FontFamily(Font(R.font.amiri))

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent {
            val dark = isSystemInDarkTheme()
            val base = Typography()
            MaterialTheme(
                colorScheme = if (dark) darkColorScheme(primary = Color(0xFF7FD6A8)) else lightColorScheme(primary = Color(0xFF17724C)),
                typography = base.copy(bodyLarge = base.bodyLarge.copy(fontFamily = amiri, fontSize = 19.sp),
                    titleLarge = base.titleLarge.copy(fontFamily = amiri, fontSize = 26.sp), labelMedium = base.labelMedium.copy(fontFamily = amiri, fontSize = 15.sp))
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { App(dark) }
            }
        }
    }
}

@Composable fun Glass(content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .65f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = .3f))
) { Column(Modifier.padding(16.dp), content = content) }

@Composable fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(on, change) }

@Composable fun App(dark: Boolean) {
    var tab by remember { mutableIntStateOf(0) }
    val bg = if (dark) listOf(Color(0xFF0B2E22), Color(0xFF101418)) else listOf(Color(0xFFCDEBD9), Color(0xFFFBF7EE))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(bg))) {
        Scaffold(containerColor = Color.Transparent, bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .6f)) {
                listOf("🕌" to "الرئيسية", "📿" to "السبحة", "⚙️" to "الإعدادات").forEachIndexed { i, (icon, t) ->
                    NavigationBarItem(tab == i, { tab = i }, { Text(icon) }, label = { Text(t) })
                }
            }
        }) { pad ->
            Box(Modifier.padding(pad).padding(horizontal = 16.dp)) {
                when (tab) { 0 -> Home(); 1 -> Tasbih(); else -> Config() }
            }
        }
    }
}

@Composable fun Home() {
    val c = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    fun locate() = runCatching {
        val lm = c.getSystemService(LocationManager::class.java)
        lm.getProviders(true).firstNotNullOfOrNull { lm.getLastKnownLocation(it) }?.let {
            c.store.edit().putFloat("lat", it.latitude.toFloat()).putFloat("lng", it.longitude.toFloat()).apply(); version++
        }
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { if (it) locate() }
    LaunchedEffect(Unit) { ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
    val today = LocalDate.now()
    val t = remember(version, today) { times(c, today) }
    val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale("ar"))
    val night = Duration.between(t[4], times(c, today.plusDays(1))[0])
    val tasks = listOf("أذكار الصباح", "أذكار المساء", "ورد القرآن", "صلاة الوتر", "صدقة ولو قليلة")
    var done by remember { mutableStateOf(c.store.getStringSet("tasks-$today", emptySet())!!.toSet()) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        item(key = "times") { Glass {
            Text("فكر — مواقيت اليوم", style = MaterialTheme.typography.titleLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                items(6, key = { it }) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(listOf("🌌","🌅","☀️","⛅","🌇","🌙")[it]); Text(names[it]); Text(t[it].format(fmt)) } }
            }
            Text("منتصف الليل: ${t[4].plus(night.dividedBy(2)).format(fmt)}")
            Text("الثلث الأخير: ${t[4].plus(night.multipliedBy(2).dividedBy(3)).format(fmt)}")
            if (c.store.getFloat("lat", 0f) == 0f) Text("المواقيت لمدينة القاهرة حتى يتوفر موقعك", style = MaterialTheme.typography.labelMedium)
        } }
        item(key = "head") { Text("عمل اليوم والليلة", style = MaterialTheme.typography.titleLarge) }
        items(tasks, key = { it }) { task -> Glass {
            Toggle(task, task in done) { done = if (it) done + task else done - task; c.store.edit().putStringSet("tasks-$today", done).apply() }
        } }
        item(key = "share") { Button({
            c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "أنجزت اليوم:\n" + done.joinToString("\n")), null))
        }, enabled = done.isNotEmpty()) { Text("مشاركة") } }
    }
}

@Composable fun Tasbih() {
    val c = LocalContext.current
    var n by remember { mutableIntStateOf(c.store.getInt("tasbih", 0)) }
    fun save(v: Int) { n = v; c.store.edit().putInt("tasbih", v).apply() }
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Button({ save(n + 1) }, Modifier.size(220.dp)) { Text("$n", fontSize = 64.sp) }
        TextButton({ save(0) }) { Text("تصفير") }
    }
}

@Composable fun Config() {
    val c = LocalContext.current
    var lock by remember { mutableStateOf(c.store.getBoolean("lock", false)) }
    var focus by remember { mutableStateOf(c.store.getBoolean("focus", false)) }
    var white by remember { mutableStateOf(c.store.getStringSet("white", emptySet())!!.toSet()) }
    var name by remember { mutableStateOf(c.store.getString("bot", "مساعد")!!) }
    var msg by remember { mutableStateOf("") }
    val apps = remember {
        val pm = c.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }.sortedBy { it.second }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        item(key = "lock") { Glass {
            Toggle("قفل التطبيقات ٣٠ دقيقة بعد الأذان", lock) { lock = it; c.store.edit().putBoolean("lock", it).apply() }
            Text("للتفعيل: افتح إمكانية الوصول ثم اختر «فكر». الاتصال والرسائل والإعدادات لا تُقفل.")
            Button({ c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("إمكانية الوصول") }
            Toggle("تأجيل إشعارات واتساب وقت الصلاة", focus) { focus = it; c.store.edit().putBoolean("focus", it).apply() }
            Button({ c.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("صلاحية الإشعارات") }
        } }
        item(key = "bot") { Glass {
            OutlinedTextField(name, { name = it; msg = "" }, label = { Text("اسم المساعد") })
            Button({
                if (isDivine(name)) msg = "ممنوع تسمية المساعد باسم الله"
                else { c.store.edit().putString("bot", name.trim()).apply(); msg = "تم الحفظ" }
            }, enabled = name.isNotBlank()) { Text("حفظ") }
            Text(msg)
        } }
        item(key = "white") { Text("استثناءات القفل", style = MaterialTheme.typography.titleLarge) }
        items(apps, key = { it.first }) { (pkg, label) ->
            Toggle(label, pkg in white) { white = if (it) white + pkg else white - pkg; c.store.edit().putStringSet("white", white).apply() }
        }
    }
}

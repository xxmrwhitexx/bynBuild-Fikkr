package app.fikr
import android.content.Intent
import android.location.LocationManager
import android.os.Build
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.*

class MainActivity : ComponentActivity() {
    private var version by mutableIntStateOf(0)
    private val ask = registerForActivityResult(RequestPermission()) { if (it) locate() }
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(if (dark) darkColorScheme(primary = Color(0xFF6FD6A8)) else lightColorScheme(primary = Color(0xFF12704F))) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    var loading by remember { mutableStateOf(true) }
                    LaunchedEffect(Unit) { delay(600); loading = false; ask.launch("android.permission.ACCESS_COARSE_LOCATION") }
                    val bg = if (dark) listOf(Color(0xFF06231B), Color(0xFF101418)) else listOf(Color(0xFFCDEFE0), Color(0xFFFAF7EF))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(bg))) {
                        if (loading) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("فكر", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
                            CircularProgressIndicator()
                        } else key(version) { App() }
                    }
                }
            }
        }
    }
    @Suppress("MissingPermission")
    private fun locate() {
        val m = getSystemService(LocationManager::class.java)
        fun save(l: android.location.Location?) {
            if (l == null) return
            prefs().edit().putFloat("lat", l.latitude.toFloat()).putFloat("lng", l.longitude.toFloat()).apply(); version++
        }
        save(m.getProviders(true).firstNotNullOfOrNull { m.getLastKnownLocation(it) })
        if (Build.VERSION.SDK_INT >= 30 && m.isProviderEnabled("network")) m.getCurrentLocation("network", null, mainExecutor) { save(it) }
    }

    @Composable private fun Glass(content: @Composable ColumnScope.() -> Unit) = Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = .65f), RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

    @Composable private fun App() {
        var tab by remember { mutableIntStateOf(0) }
        Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface, bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .7f)) {
                listOf("🏠" to "الرئيسية", "📿" to "السبحة", "⚙️" to "الإعدادات").forEachIndexed { i, (icon, label) ->
                    NavigationBarItem(tab == i, { tab = i }, { Text(icon) }, label = { Text(label) })
                }
            }
        }) { pad ->
            LazyColumn(Modifier.padding(pad).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) { 0 -> home(); 1 -> item("s") { Tasbih() }; else -> settings() }
            }
        }
    }

    private fun LazyListScope.home() {
        val f = SimpleDateFormat("h:mm a", Locale.US)
        val t = times(LocalDate.now(), lat(), lng())
        val fajr = times(LocalDate.now().plusDays(1), lat(), lng())[0]
        val night = fajr - t[4]
        item("times") { Glass {
            Text("مواقيت الصلاة" + if (prefs().contains("lat")) "" else " (القاهرة حتى تحديد موقعك)")
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(18.dp)) {
                val icons = listOf("🌄", "🌅", "☀️", "🌤️", "🌇", "🌙")
                NAMES.forEachIndexed { i, n -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(icons[i]); Text(n); Text(f.format(Date(t[i])))
                } }
            }
            Text("منتصف الليل: ${f.format(Date(t[4] + night / 2))}")
            Text("الثلث الأخير: ${f.format(Date(fajr - night / 3))}")
            Text("🧭 القبلة: ${qibla(lat(), lng())}° من الشمال")
        } }
        item("tasks") { Glass {
            val tasks = listOf("الصلوات الخمس", "أذكار الصباح", "ورد القرآن", "أذكار المساء", "الوتر")
            val done = remember { mutableStateListOf<Boolean>().apply { addAll(tasks.indices.map { prefs().getBoolean("${LocalDate.now()}-t$it", false) }) } }
            Text("عمل اليوم والليلة", style = MaterialTheme.typography.titleLarge)
            tasks.forEachIndexed { i, name -> Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(done[i], { done[i] = it; prefs().edit().putBoolean("${LocalDate.now()}-t$i", it).apply() }); Text(name)
            } }
            Button({
                val text = "أنجزت ${done.count { it }} من ${tasks.size} من مهام اليوم - تطبيق فكر"
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "مشاركة"))
            }) { Text("مشاركة") }
        } }
    }

    @Composable private fun Tasbih() = Glass {
        var n by remember { mutableIntStateOf(prefs().getInt("count", 0)) }
        fun set(v: Int) { n = v; prefs().edit().putInt("count", v).apply() }
        Text("$n", style = MaterialTheme.typography.displayLarge)
        Button({ set(n + 1) }, Modifier.fillMaxWidth().height(140.dp)) { Text("سبّح") }
        TextButton({ set(0) }) { Text("تصفير") }
    }

    private fun LazyListScope.settings() {
        item("perm") { Glass {
            Text("قفل التطبيقات وقت الأذان", style = MaterialTheme.typography.titleLarge)
            Text("خدمة إمكانية الوصول تعرف التطبيق المفتوح فقط لعرض شاشة القفل. لإيقافها: نفس صفحة الإعدادات.")
            Button({ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("تفعيل القفل") }
            OutlinedButton({ startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("إخفاء إشعارات واتساب وقت الصلاة") }
            var mins by remember { mutableIntStateOf(prefs().getInt("mins", 20)) }
            Text("مدة القفل: $mins دقيقة")
            Slider(mins.toFloat(), { mins = it.toInt(); prefs().edit().putInt("mins", mins).apply() }, valueRange = 5f..45f)
            listOf(0, 2, 3, 4, 5).forEach { i ->
                var on by remember { mutableStateOf(prefs().getBoolean("on$i", true)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(on, { on = it; prefs().edit().putBoolean("on$i", it).apply() }); Text("  " + NAMES[i])
                }
            }
        } }
        item("name") { Glass {
            var name by remember { mutableStateOf(prefs().getString("bot", "")!!) }
            var msg by remember { mutableStateOf("") }
            OutlinedTextField(name, { name = it; msg = "" }, label = { Text("اسم المساعد") })
            Button({
                msg = if (forbidden(name)) "ممنوع تسمية المساعد باسم الله" else {
                    prefs().edit().putString("bot", name.trim()).apply(); "تم الحفظ"
                }
            }) { Text("حفظ") }
            Text(msg)
        } }
        item("h") { Text("تطبيقات لا تُقفل أبدًا") }
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.distinctBy { it.first }.sortedBy { it.second }
        items(apps, key = { it.first }) { (pkg, label) ->
            var on by remember { mutableStateOf(pkg in prefs().getStringSet("white", emptySet())!!) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(on, {
                    on = it
                    val set = prefs().getStringSet("white", emptySet())!!.toMutableSet()
                    if (it) set.add(pkg) else set.remove(pkg)
                    prefs().edit().putStringSet("white", set).apply()
                }); Text(label)
            }
        }
    }
}

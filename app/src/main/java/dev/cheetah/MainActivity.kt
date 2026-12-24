@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.cheetah
import android.os.*
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b); enableEdgeToEdge()
    val prefs = getSharedPreferences("app", MODE_PRIVATE)
    setContent {
      val c = LocalContext.current
      MaterialExpressiveTheme(colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c)) {
        Surface(Modifier.fillMaxSize()) {
          var seen by remember { mutableStateOf(prefs.getBoolean("seen", false)) }
          if (seen) Main() else Onboarding { prefs.edit().putBoolean("seen", true).apply(); seen = true }
        }
      }
    }
  }
}

@Composable fun Onboarding(done: () -> Unit) {
  val pages = listOf(
    "PRIVATE BUILD" to "THIS IS A PRIVATE DEV BUILD, DO NOT RELEASE TO THE PUBLIC",
    "Meet Cheetah" to "One app for your Pixel 7 Pro: check its health and dig into its insides.",
    "Simple or deep" to "Presets, Advanced sliders and Developer mode arrive in the next stages.",
    "Catch and fix" to "Live health now. Crash viewing and reversible fixes are coming.")
  var i by remember { mutableIntStateOf(0) }
  val t = rememberInfiniteTransition(label = "m")
  val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2500), RepeatMode.Reverse), label = "a")
  val pop = remember { Animatable(0f) }
  LaunchedEffect(i) { pop.snapTo(0.4f); pop.animateTo(1f, spring(0.35f, 200f)) }
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
      val col = if (i == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
      Box(Modifier.size((140 + 80 * a).dp * pop.value).rotate(180 * a)
        .background(col, RoundedCornerShape((50 - 35 * a).toInt())))
    }
    Text(pages[i].first, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
    Text(pages[i].second, style = MaterialTheme.typography.titleLarge)
    Button({ if (i < pages.lastIndex) i++ else done() }, Modifier.align(Alignment.End).height(64.dp)) {
      Text(if (i == 0) "I understand" else if (i == pages.lastIndex) "Get started" else "Next")
    }
  }
}

fun su(cmd: String): String = try {
  val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
  val out = p.inputStream.bufferedReader().readText().trim()
  if (p.waitFor() == 0) out else "Unavailable"
} catch (e: Exception) { "No root" }

const val PS = "/sys/class/power_supply/battery/"
fun num(f: String) = su("cat $PS$f").toLongOrNull()

fun read(c: android.content.Context): Map<String, String> {
  val b = c.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
  val m = android.app.ActivityManager.MemoryInfo().also { c.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(it) }
  val full = num("charge_full"); val design = num("charge_full_design")
  val fs = StatFs(Environment.getDataDirectory().path)
  return mapOf(
    "Root" to if (su("id").startsWith("uid=0")) "Granted" else "Denied",
    "Level" to "${b?.getIntExtra("level", -1) ?: "?"}%",
    "Capacity" to if (full != null && design != null && design > 0) "${full * 100 / design}% of design" else "?",
    "Cycles" to "${b?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 } ?: num("cycle_count") ?: "?"}",
    "Temperature" to (b?.getIntExtra("temperature", -1)?.takeIf { it >= 0 }?.let { "${it / 10.0} °C" } ?: "?"),
    "RAM free" to "%.1f of %.1f GB".format(m.availMem / 1073741824.0, m.totalMem / 1073741824.0),
    "Storage free" to "${fs.availableBytes / 1_000_000_000} of ${fs.totalBytes / 1_000_000_000} GB",
    "CPU governor" to su("cat /sys/devices/system/cpu/cpufreq/policy0/scaling_governor"),
    "CPU max (kHz)" to su("cat /sys/devices/system/cpu/cpufreq/policy*/scaling_max_freq").replace("\n", " / "),
    "Kernel" to (System.getProperty("os.version") ?: "?"))
}

@Composable fun Main() {
  var tab by remember { mutableIntStateOf(0) }
  var data by remember { mutableStateOf<Map<String, String>?>(null) }
  val c = LocalContext.current
  var retry by remember { mutableIntStateOf(0) }
  LaunchedEffect(retry) { while (true) { data = withContext(Dispatchers.IO) { read(c) }; delay(5000) } }
  Scaffold(bottomBar = {
    NavigationBar { listOf("Home", "Health").forEachIndexed { n, s ->
      NavigationBarItem(tab == n, { tab = n }, icon = { Text(if (n == 0) "⌂" else "♥") }, label = { Text(s) }) } }
  }) { pad ->
    Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(if (tab == 0) "Cheetah" else "Health", style = MaterialTheme.typography.displayMedium)
      val d = data
      if (d == null) LoadingIndicator() else {
        if (d["Root"] == "Denied") Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
          Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Root denied", style = MaterialTheme.typography.headlineSmall)
            Text("Open Magisk, go to Superuser, turn on Cheetah, then tap Retry.")
            Button({ data = null; retry++ }) { Text("Retry") }
          }
        }
        if (tab == 1) LinearWavyProgressIndicator(progress = { (d["Level"]?.removeSuffix("%")?.toFloatOrNull() ?: 0f) / 100 }, modifier = Modifier.fillMaxWidth())
        val keys = if (tab == 0) listOf("CPU governor", "CPU max (kHz)", "Kernel", "Level") else listOf("Level", "Capacity", "Cycles", "Temperature", "RAM free", "Storage free")
        keys.forEach { k -> ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
          Column(Modifier.padding(20.dp)) { Text(k); Text(d[k] ?: "?", style = MaterialTheme.typography.headlineSmall) } } }
      }
    }
  }
}

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.cheetah
import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

fun su(cmd: String): String = try {
  val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
  p.inputStream.bufferedReader().readText().trim().also { p.waitFor() }
} catch (e: Exception) { "No root: ${e.message}" }
fun cat(f: String) = su("cat $f 2>/dev/null")
suspend fun io(cmd: String) = withContext(Dispatchers.IO) { su(cmd) }

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b); enableEdgeToEdge()
    val p = getSharedPreferences("app", MODE_PRIVATE)
    setContent {
      val c = LocalContext.current
      MaterialExpressiveTheme(colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c)) {
        Surface(Modifier.fillMaxSize()) {
          var seen by remember { mutableStateOf(p.getBoolean("seen", false)) }
          if (seen) App(p) { seen = false } else Onboarding { p.edit().putBoolean("seen", true).apply(); seen = true }
        }
      }
    }
  }
}

@Composable fun Onboarding(done: () -> Unit) {
  val pages = listOf("Private build" to "THIS IS A PRIVATE DEV BUILD, DO NOT RELEASE TO THE PUBLIC",
    "Meet Cheetah" to "One app for your Pixel 7 Pro: tune it, check its health and dig into its insides.",
    "Simple or deep" to "Tap a preset, open Advanced sliders, or go Developer for raw values.",
    "Catch and fix" to "Read crash traces and try fixes. Every change asks first.")
  val s = rememberPagerState { pages.size }; val scope = rememberCoroutineScope()
  val a by rememberInfiniteTransition(label = "").animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "")
  val col = MaterialTheme.colorScheme
  Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    HorizontalPager(s, Modifier.weight(1f)) { i ->
      val pop by animateFloatAsState(if (s.currentPage == i) 1f else .5f, spring(.4f, 180f), label = "")
      Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().scale(pop), Alignment.Center) {
          LoadingIndicator(Modifier.size(280.dp), color = if (i == 0) col.error else col.primary)
          Box(Modifier.align(Alignment.TopStart).offset(y = (60 * a).dp).rotate(120 * a).size(80.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(col.tertiary))
          Box(Modifier.align(Alignment.BottomEnd).offset(y = (-60 * a).dp).rotate(-150 * a).size(100.dp).clip(MaterialShapes.Clover4Leaf.toShape()).background(col.secondary))
        }
        Text(pages[i].first, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
        Text(pages[i].second, style = MaterialTheme.typography.titleLarge)
      }
    }
    Row(Modifier.padding(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(pages.size) { val w by animateDpAsState(if (it == s.currentPage) 32.dp else 10.dp, spring(.4f), label = "")
        Box(Modifier.size(w.coerceAtLeast(4.dp), 10.dp).clip(MaterialTheme.shapes.large).background(if (it == s.currentPage) col.primary else col.outlineVariant)) }
      Spacer(Modifier.weight(1f))
      Button({ if (s.currentPage < pages.lastIndex) scope.launch { s.animateScrollToPage(s.currentPage + 1) } else done() }, ButtonDefaults.shapes(), Modifier.height(72.dp)) {
        Text(if (s.currentPage == 0) "I understand" else if (s.currentPage == pages.lastIndex) "Get started" else "Next") }
    }
  }
}

@Composable fun Panel(title: String, body: @Composable ColumnScope.() -> Unit) =
  ElevatedCard(Modifier.fillMaxWidth().animateContentSize(spring(.6f)), shape = MaterialTheme.shapes.extraLarge) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); body() } }
@Composable fun Chips(items: List<String>, sel: String, pick: (String) -> Unit) =
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    items.forEach { ToggleButton(it == sel, { _ -> pick(it) }) { Text(it) } } }
@Composable fun Mono(s: String) = Text(s, fontFamily = FontFamily.Monospace, fontSize = 12.sp)

@Composable fun App(p: SharedPreferences, replay: () -> Unit) {
  var tab by remember { mutableIntStateOf(0) }
  var root by remember { mutableStateOf<Boolean?>(null) }
  var tries by remember { mutableIntStateOf(0) }
  var ask by remember { mutableStateOf<String?>(null) }
  var result by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()
  LaunchedEffect(tries) { root = io("id").startsWith("uid=0") }
  val names = listOf("Home", "Tune", "Health", "Crashes", "Dev")
  Scaffold(bottomBar = { ShortNavigationBar { names.forEachIndexed { i, n ->
    ShortNavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(listOf("⌂", "≋", "♥", "⚠", "⌘")[i]) }, label = { Text(n) }) } } }) { pad ->
    Column(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(names[tab], style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
      when (root) {
        null -> Loader()
        false -> Panel("Root denied") { Text("Open Magisk, go to Superuser, turn on Cheetah, then retry."); Button({ root = null; tries++ }, ButtonDefaults.shapes()) { Text("Retry") } }
        else -> if (tab == 4) Dev { ask = it } else Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          when (tab) { 0 -> Home(p, replay) { ask = it }; 1 -> Tune { ask = it }; 2 -> Health(p); else -> Crashes { ask = it } }
          Spacer(Modifier.height(16.dp)) }
      }
    }
  }
  ask?.let { cmd -> AlertDialog({ ask = null }, title = { Text("Run as root?") }, text = { Mono(cmd) },
    confirmButton = { Button({ ask = null; scope.launch { result = io(cmd).ifBlank { "Done" } } }) { Text("Run") } },
    dismissButton = { TextButton({ ask = null }) { Text("Cancel") } }) }
  result?.let { AlertDialog({ result = null }, title = { Text("Output") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { Mono(it.take(20000)) } },
    confirmButton = { TextButton({ result = null }) { Text("Close") } }) }
}

const val CPU = "/sys/devices/system/cpu/cpufreq/policy"
const val GPU = "/sys/devices/platform/1c500000.mali"
data class Ctl(val name: String, val path: String, val opts: List<Long>, val now: Long)
fun freqs() = (listOf(0, 4, 6).map { Triple("CPU policy$it", "$CPU$it/scaling_max_freq", "$CPU$it/scaling_available_frequencies") } +
  Triple("GPU", "$GPU/scaling_max_freq", "$GPU/available_frequencies")).mapNotNull { (n, f, a) ->
    val o = cat(a).split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }.sorted()
    if (o.isEmpty()) null else Ctl(n, f, o, cat(f).toLongOrNull() ?: o.last()) }
fun preset(frac: Double) = freqs().joinToString("; ") { "echo ${it.opts[((it.opts.size - 1) * frac).toInt()]} > ${it.path}" }

@Composable fun Home(p: SharedPreferences, replay: () -> Unit, ask: (String) -> Unit) {
  val scope = rememberCoroutineScope(); var info by remember { mutableStateOf("") }
  LaunchedEffect(Unit) { info = io("echo Android $(getprop ro.build.version.release); getprop ro.build.display.id; uname -r; echo SELinux $(getenforce); uptime -p") }
  Panel("Presets") {
    Chips(listOf("Battery", "Balanced", "Performance"), "") { n -> scope.launch { ask(withContext(Dispatchers.IO) { preset(if (n == "Battery") .5 else if (n == "Balanced") .8 else 1.0) }) } }
    Text("Caps CPU and GPU clocks. A reboot restores defaults.") }
  Panel("This phone") { Mono(info) }
  Panel("Settings") {
    var every by remember { mutableStateOf("${p.getInt("every", 3)} s") }
    Text("Health refresh")
    Chips(listOf("1 s", "3 s", "10 s"), every) { every = it; p.edit().putInt("every", it.dropLast(2).toInt()).apply() }
    OutlinedButton({ replay() }, ButtonDefaults.shapes()) { Text("Replay onboarding") } }
}

@Composable fun Tune(ask: (String) -> Unit) {
  var mode by remember { mutableStateOf("Simple") }
  var list by remember { mutableStateOf<List<Ctl>?>(null) }
  LaunchedEffect(Unit) { list = withContext(Dispatchers.IO) { freqs() } }
  Chips(listOf("Simple", "Advanced"), mode) { mode = it }
  Panel("Display") {
    Text("Peak refresh rate")
    Chips(listOf("60", "90", "120"), "") { ask("settings put system peak_refresh_rate $it; settings put system min_refresh_rate 60") }
    Text("Resolution")
    Chips(listOf("1080x2340", "1440x3120", "reset"), "") { ask("wm size $it") }
    Text("High brightness mode (uses more power, adds heat)")
    Chips(listOf("On", "Off"), "") { ask("echo ${if (it == "On") 1 else 0} > /sys/class/backlight/panel0-backlight/hbm_mode") } }
  if (mode == "Advanced") list?.forEach { c -> Panel(c.name) {
    var v by remember { mutableFloatStateOf(c.opts.indexOf(c.now).coerceAtLeast(0).toFloat()) }
    val f = c.opts[v.toInt().coerceIn(0, c.opts.lastIndex)]
    Text("Max ${f / 1000} MHz", style = MaterialTheme.typography.headlineMedium)
    Slider(v, { v = it }, valueRange = 0f..c.opts.lastIndex.toFloat().coerceAtLeast(1f), steps = (c.opts.size - 2).coerceAtLeast(0))
    Button({ ask("echo $f > ${c.path}") }, ButtonDefaults.shapes()) { Text("Apply") }
  } }
  if (mode == "Advanced") Panel("CPU governor") {
    var g by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) { g = io("cat ${CPU}0/scaling_available_governors").split(" ").filter { it.isNotBlank() } }
    Chips(g, "") { ask("for f in $CPU*/scaling_governor; do echo $it > \$f; done") } }
  OutlinedButton({ ask("wm size reset; settings delete system peak_refresh_rate; settings delete system min_refresh_rate; " + (list ?: emptyList()).joinToString("; ") { "echo ${it.opts.last()} > ${it.path}" }) }, ButtonDefaults.shapes()) { Text("Reset to stock limits") }
}

@Composable fun Health(p: SharedPreferences) {
  val c = LocalContext.current
  var d by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
  var level by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) { while (true) {
    level = (c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra("level", 0) ?: 0) / 100f
    d = withContext(Dispatchers.IO) { listOf(
      "Battery" to "cd /sys/class/power_supply/battery; for f in capacity status health cycle_count temp voltage_now current_now charge_full charge_full_design; do echo \"\$f: $(cat \$f)\"; done",
      "Memory" to "grep -E 'MemTotal|MemAvailable|SwapTotal|SwapFree' /proc/meminfo",
      "Storage" to "df -h /data",
      "CPU now (kHz)" to "grep . /sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq | sed 's#.*/cpu\\([0-9]\\)/.*:#cpu\\1: #'",
      "Thermals (m°C)" to "for z in /sys/class/thermal/thermal_zone*; do echo \"$(cat \$z/type): $(cat \$z/temp 2>/dev/null)\"; done").map { it.first to su(it.second) } }
    delay(p.getInt("every", 3) * 1000L) } }
  Box(Modifier.fillMaxWidth(), Alignment.Center) {
    CircularWavyProgressIndicator(progress = { level }, modifier = Modifier.size(160.dp))
    Text("${(level * 100).toInt()}%", style = MaterialTheme.typography.headlineLarge) }
  if (d.isEmpty()) Loader()
  d.forEach { Panel(it.first) { Mono(it.second) } }
}

@Composable fun Crashes(ask: (String) -> Unit) {
  var list by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
  var open by remember { mutableStateOf("") }
  LaunchedEffect(Unit) { list = io("logcat -b crash -d -v raw").split("FATAL EXCEPTION").drop(1)
    .map { (Regex("Process: ([A-Za-z0-9._]+)").find(it)?.groupValues?.get(1) ?: "unknown") to it } }
  val l = list ?: return Loader()
  if (l.isEmpty()) Panel("No Java crashes") { Text("The crash log is empty.") }
  l.groupBy { it.first }.forEach { (pkg, v) -> Panel("$pkg · ${v.size}") {
    val trace = v.last().second
    Mono(trace.lines().firstOrNull { "Exception" in it || "Error" in it } ?: "")
    TextButton({ open = if (open == pkg) "" else pkg }) { Text(if (open == pkg) "Hide trace" else "View trace") }
    if (open == pkg) Mono(trace.take(8000))
    if (pkg != "unknown") {
      Chips(listOf("Restart app", "Clear cache"), "") { ask(if (it == "Restart app") "am force-stop $pkg" else "rm -rf /data/data/$pkg/cache/*") }
      Regex("Need ([A-Za-z0-9._]+\\.permission\\.[A-Z_]+)").find(trace)?.let { m ->
        Button({ ask("pm grant $pkg ${m.groupValues[1]}") }, ButtonDefaults.shapes()) { Text("Try granting permission") } } } } }
}

@Composable fun Dev(ask: (String) -> Unit) {
  var mode by remember { mutableStateOf("getprop") }
  var q by remember { mutableStateOf("") }
  var arg by remember { mutableStateOf("") }
  var out by remember { mutableStateOf(emptyList<String>()) }
  val scope = rememberCoroutineScope()
  fun load(cmd: String) = scope.launch { out = listOf("Loading…"); out = io("$cmd 2>&1 | head -n 20000").lines() }
  val cmds = mapOf("getprop" to "getprop", "dumpsys" to "dumpsys -l", "logcat" to "logcat -d -t 3000", "dmesg" to "dmesg", "sysfs" to "ls /sys", "settings" to "for n in system secure global; do echo [\$n]; settings list \$n; done", "shell" to "id")
  LaunchedEffect(mode) { load(cmds.getValue(mode)) }
  Chips(cmds.keys.toList(), mode) { mode = it; arg = "" }
  OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Filter") }, singleLine = true)
  if (mode in listOf("shell", "sysfs", "dumpsys")) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(arg, { arg = it }, Modifier.weight(1f), label = { Text(if (mode == "shell") "Command" else if (mode == "sysfs") "Path" else "Service") }, singleLine = true)
    Button({ when (mode) { "shell" -> ask(arg); "dumpsys" -> load("dumpsys '${arg.replace("'", "")}'")
      else -> { val a = "'${arg.replace("'", "")}'"; load("if [ -d $a ]; then ls -l $a; else cat $a; fi") } } }) { Text("Go") } }
  LazyColumn(Modifier.fillMaxSize()) { items(out.filter { it.contains(q, true) }) { Mono(it) } }
}

// Centers in the whole window, regardless of where it is called from
@Composable fun Loader() = androidx.compose.ui.window.Popup(popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
  override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
    IntOffset((windowSize.width - popupContentSize.width) / 2, (windowSize.height - popupContentSize.height) / 2)
}) { LoadingIndicator(Modifier.size(96.dp)) }

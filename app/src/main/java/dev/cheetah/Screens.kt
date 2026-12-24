@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.cheetah
import android.content.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

private val STATS = """
b=/sys/class/power_supply/battery
for f in capacity temp voltage_now current_now cycle_count charge_full charge_full_design status; do echo "§f=§(cat §b/§f)"; done
for i in 0 1 2 3 4 5 6 7; do echo "cpu§i=§(cat /sys/devices/system/cpu/cpu§i/cpufreq/scaling_cur_freq)"; done
echo "gpu=§(cat /sys/devices/platform/28000000.mali/cur_freq)"
awk '/^(MemTotal|MemAvailable|SwapTotal|SwapFree):/{sub(":","",§1); print §1"="§2}' /proc/meminfo
df -k /data | awk 'END{print "diskTotal="§2; print "diskFree="§4}'
echo "uptime=§(uptime -p)"
for z in /sys/class/thermal/thermal_zone*; do echo "T:§(cat §z/type)=§(cat §z/temp)"; done 2>/dev/null
""".replace('§', '$')

class Live { var now by mutableStateOf<Map<String, String>>(emptyMap()); val hist = mutableStateMapOf<String, List<Float>>()
  fun n(k: String) = now[k]?.toFloatOrNull() ?: 0f
  val watts get() = kotlin.math.abs(n("voltage_now") / 1e6f * n("current_now") / 1e6f)
  val cpu get() = (0..7).map { n("cpu$it") / 1000 }.average().toFloat()
  val ramUsed get() = (n("MemTotal") - n("MemAvailable")) / 1048576 }

@Composable fun live(p: SharedPreferences): Live {
  val l = remember { Live() }
  LaunchedEffect(Unit) { while (true) {
    l.now = io(STATS).lines().filter { "=" in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    mapOf("Battery temperature" to l.n("temp") / 10, "Power draw" to l.watts, "CPU average" to l.cpu, "GPU clock" to l.n("gpu") / 1000, "Memory used" to l.ramUsed)
      .forEach { (k, v) -> l.hist[k] = ((l.hist[k] ?: emptyList()) + v).takeLast(60) }
    delay(p.getInt("every", 3) * 1000L) } }
  return l
}

@Composable fun Graph(title: String, unit: String, data: List<Float>) = Panel(title) {
  Text("%.1f %s".format(data.lastOrNull() ?: 0f, unit), style = MaterialTheme.typography.displaySmall)
  val col = MaterialTheme.colorScheme.primary
  val lo = data.minOrNull() ?: 0f; val hi = data.maxOrNull() ?: 1f
  Canvas(Modifier.fillMaxWidth().height(90.dp)) {
    if (data.size > 1) {
      val line = Path()
      data.forEachIndexed { i, v -> val x = size.width * i / (data.size - 1); val y = size.height * (1 - (v - lo) / (hi - lo).coerceAtLeast(0.1f))
        if (i == 0) line.moveTo(x, y) else line.lineTo(x, y) }
      drawPath(line, col, style = Stroke(4.dp.toPx()))
    } }
  Text("Low %.1f · High %.1f".format(lo, hi))
}
@Composable fun Meter(name: String, value: String, frac: Float) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(name); Text(value) }
  LinearWavyProgressIndicator(progress = { frac.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
}

@Composable fun Home(p: SharedPreferences, replay: () -> Unit, ask: (String) -> Unit) {
  val l = live(p); val scope = rememberCoroutineScope(); val c = LocalContext.current
  if (l.now.isEmpty()) return Loader()
  Panel("Battery now") {
    Text("${l.n("capacity").toInt()}%", style = MaterialTheme.typography.displayLarge)
    Meter(l.now["status"] ?: "", "%.1f °C · %.1f W".format(l.n("temp") / 10, l.watts), l.n("capacity") / 100) }
  Panel("Presets") {
    Chips(listOf("Battery", "Balanced", "Performance"), "") { n -> scope.launch { ask(withContext(Dispatchers.IO) { preset(if (n == "Battery") .5 else if (n == "Balanced") .8 else 1.0) }) } } }
  Graph("CPU average", "MHz", l.hist["CPU average"].orEmpty())
  Graph("GPU clock", "MHz", l.hist["GPU clock"].orEmpty())
  Graph("Memory used", "GB", l.hist["Memory used"].orEmpty())
  Panel("This phone") {
    Text("${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}\n${android.os.Build.DISPLAY}\nKernel ${System.getProperty("os.version")}\n${l.now["uptime"]}") }
  Panel("Settings") {
    var every by remember { mutableStateOf("${p.getInt("every", 3)} s") }
    Text("Refresh interval"); Chips(listOf("1 s", "3 s", "10 s"), every) { every = it; p.edit().putInt("every", it.dropLast(2).toInt()).apply() }
    Text("Theme"); Chips(listOf("Dynamic", "AMOLED", "Lime", "Rose"), themeName) { themeName = it; p.edit().putString("theme", it).apply() }
    OutlinedButton({ replay() }, ButtonDefaults.shapes()) { Text("Replay onboarding") } }
}

fun share(c: Context, text: String) = c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.take(100000)), "Share"))

@Composable fun Health(p: SharedPreferences) {
  val l = live(p); val c = LocalContext.current
  var tab by remember { mutableStateOf("Battery") }
  if (l.now.isEmpty()) return Loader()
  Chips(listOf("Battery", "Thermals", "CPU", "Memory"), tab) { tab = it }
  when (tab) {
    "Battery" -> {
      val wear = l.n("charge_full") / l.n("charge_full_design").coerceAtLeast(1f)
      Panel("Battery wear") { Meter("Capacity left", "${(wear * 100).toInt()}%", wear)
        Text("${(l.n("charge_full") / 1000).toInt()} of ${(l.n("charge_full_design") / 1000).toInt()} mAh · ${l.n("cycle_count").toInt()} cycles\n%.2f V · %.0f mA".format(l.n("voltage_now") / 1e6, l.n("current_now") / 1000)) }
      Graph("Power draw", "W", l.hist["Power draw"].orEmpty())
      Graph("Battery temperature", "°C", l.hist["Battery temperature"].orEmpty()) }
    "Thermals" -> Panel("Thermal sensors") {
      l.now.filterKeys { it.startsWith("T:") }.mapNotNull { (k, v) -> v.toFloatOrNull()?.let { k.drop(2) to it / 1000 } }
        .filter { it.second in 1f..150f }.sortedByDescending { it.second }.forEach { Meter(it.first, "%.1f °C".format(it.second), it.second / 90) } }
    "CPU" -> Panel("CPU cores") { (0..7).forEach { i ->
      val mhz = l.n("cpu$i") / 1000; val max = if (i < 4) 1803f else if (i < 6) 2348f else 2850f
      Meter("Core $i", if (mhz == 0f) "offline" else "${mhz.toInt()} MHz", mhz / max) } }
    else -> {
      Panel("Memory") {
        Meter("RAM", "%.1f GB used".format(l.ramUsed), l.ramUsed * 1048576 / l.n("MemTotal").coerceAtLeast(1f))
        Meter("Swap", "%.1f GB used".format((l.n("SwapTotal") - l.n("SwapFree")) / 1048576), 1 - l.n("SwapFree") / l.n("SwapTotal").coerceAtLeast(1f)) }
      Panel("Storage") { Meter("Data partition", "%.1f GB free".format(l.n("diskFree") / 1048576), 1 - l.n("diskFree") / l.n("diskTotal").coerceAtLeast(1f)) } }
  }
  FilledTonalButton({ share(c, l.now.entries.joinToString("\n") { "${it.key}: ${it.value}" }) }, ButtonDefaults.shapes()) { Text("Share health report") }
}

fun explain(t: String) = when {
  "permission" in t.lowercase() || "SecurityException" in t -> "The app tried something it lacks permission for."
  "OutOfMemory" in t -> "The app ran out of memory."
  "NullPointer" in t -> "A bug in the app: something it expected was missing."
  "SIGSEGV" in t -> "Native code accessed invalid memory."
  "SIGABRT" in t -> "Native code deliberately aborted after detecting a problem."
  "NoSuchMethod" in t || "NoClassDef" in t -> "Often a mismatch between the app and this Android or ROM version."
  else -> "No plain explanation. Read the trace below." }

@Composable fun Crashes(ask: (String) -> Unit) {
  val c = LocalContext.current
  var kind by remember { mutableStateOf("Java") }
  var q by remember { mutableStateOf("") }
  var list by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
  var open by remember { mutableStateOf("") }
  LaunchedEffect(kind) { list = null; list = when (kind) {
    "Java" -> io("logcat -b crash -d -v raw").split("FATAL EXCEPTION").drop(1).map { (Regex("Process: ([A-Za-z0-9._]+)").find(it)?.groupValues?.get(1) ?: "unknown") to it }
    "Native" -> io("logcat -b crash -d -v raw").split("*** *** ***").drop(1).map { (Regex(">>> (\\S+) <<<").find(it)?.groupValues?.get(1) ?: "unknown") to it }
    "ANR" -> io("ls -t /data/anr | head -20").lines().filter { it.isNotBlank() }.map { it to io("head -c 8000 '/data/anr/$it'") }
    else -> listOf("Boot reason" to io("getprop sys.boot.reason.last; getprop persist.sys.boot.reason.history"), "Kernel log from last crash" to io("tail -c 8000 /sys/fs/pstore/console-ramoops*")) } }
  Chips(listOf("Java", "Native", "ANR", "Reboots"), kind) { kind = it; open = "" }
  OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Search crashes") }, singleLine = true)
  val l = list ?: return Loader()
  val found = l.filter { it.first.contains(q, true) || it.second.contains(q, true) }
  if (found.isEmpty()) Panel("Nothing found") { Text("No matching entries.") }
  found.groupBy { it.first }.forEach { (name, v) -> val t = v.last().second
    Panel("$name · ${v.size}") {
      if (kind == "Java" || kind == "Native") Text(explain(t))
      TextButton({ open = if (open == name) "" else name }) { Text(if (open == name) "Hide details" else "View details") }
      if (open == name) Mono(t.take(8000))
      OutlinedButton({ share(c, "$name\n$t") }) { Text("Share") }
      if (kind == "Java" && name != "unknown") {
        Chips(listOf("Restart app", "Clear cache"), "") { ask(if (it == "Restart app") "am force-stop $name" else "rm -rf /data/data/$name/cache/*") }
        Regex("Need ([A-Za-z0-9._]+\\.permission\\.[A-Z_]+)").find(t)?.let { m -> Button({ ask("pm grant $name ${m.groupValues[1]}") }) { Text("Try granting permission") } } } } }
}

@Composable fun Dev(ask: (String) -> Unit) {
  var mode by remember { mutableStateOf("Files") }
  var dir by remember { mutableStateOf("/sys") }
  var file by remember { mutableStateOf<String?>(null) }
  var q by remember { mutableStateOf("") }
  var arg by remember { mutableStateOf("") }
  var out by remember { mutableStateOf(emptyList<String>()) }
  val cmds = mapOf("Props" to "getprop", "Services" to "dumpsys -l", "Logcat" to "logcat -d -t 2000", "Kernel" to "dmesg", "Settings" to "for n in system secure global; do echo [\$n]; settings list \$n; done", "Processes" to "ps -A -o PID,USER,RSS,NAME")
  val scope = rememberCoroutineScope()
  fun run(cmd: String) = scope.launch { out = listOf("Loading…"); out = io("$cmd 2>&1 | head -n 5000").lines() }
  LaunchedEffect(mode, dir) { file = null; out = emptyList(); if (mode == "Files") run("ls -p '$dir'") else cmds[mode]?.let { run(it) } }
  Chips(listOf("Files", "Shell") + cmds.keys, mode) { mode = it; q = "" }
  if (mode == "Files") {
    Chips(listOf("Up", "/sys", "/proc", "/dev"), "") { file = null; dir = if (it == "Up") dir.substringBeforeLast('/').ifEmpty { "/" } else it }
    Text(file ?: dir)
    Text("Reading some hardware files can reboot the phone.", color = MaterialTheme.colorScheme.error) }
  if (mode == "Shell" || mode == "Services" || file != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(arg, { arg = it }, Modifier.weight(1f), label = { Text(if (file != null) "New value" else if (mode == "Shell") "Command" else "Service name") }, singleLine = true)
    Button({ val f = file; if (f != null) ask(write(f, arg)) else if (mode == "Shell") ask(arg) else run("dumpsys '${safe(arg)}'") }) { Text(if (file != null) "Write" else "Go") } }
  OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Filter") }, singleLine = true)
  LazyColumn(Modifier.fillMaxSize()) { items(out.filter { it.contains(q, true) }) { line ->
    if (mode == "Files" && file == null) TextButton({
      val path = dir.trimEnd('/') + "/" + line.trimEnd('/')
      if ("'" !in path) { if (line.endsWith("/")) { dir = path; q = "" } else { file = path; q = ""; run("timeout 2 head -c 4000 '$path'") } }
    }) { Text(line) } else Mono(line) } }
}

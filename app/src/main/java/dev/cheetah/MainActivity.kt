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
      themeName = p.getString("theme", "Dynamic")!!
      MaterialExpressiveTheme(colorScheme = scheme(c)) {
        Surface(Modifier.fillMaxSize()) {
          var seen by remember { mutableStateOf(p.getBoolean("seen", false)) }
          if (seen) App(p) { seen = false } else Onboarding { p.edit().putBoolean("seen", true).apply(); seen = true }
        }
      }
    }
  }
}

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
    ShortNavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { NavIcon(i, tab == i) }, label = { Text(n) }) } } }) { pad ->
    Column(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(names[tab], style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
      when (root) {
        null -> Loader()
        false -> Panel("Root denied") { Text("Open Magisk, go to Superuser, turn on Cheetah, then retry."); Button({ root = null; tries++ }, ButtonDefaults.shapes()) { Text("Retry") } }
        else -> if (tab == 4) Dev { ask = it } else Slide(tab) { t -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          when (t) { 0 -> Home(p, replay) { ask = it }; 1 -> Tune { ask = it }; 2 -> Health(p); else -> Crashes { ask = it } }
          Spacer(Modifier.height(16.dp)) } }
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
const val GPU = "/sys/devices/platform/28000000.mali"
data class Ctl(val name: String, val path: String, val opts: List<Long>, val now: Long)
fun freqs() = (listOf(0, 4, 6).map { Triple("CPU policy$it", "$CPU$it/scaling_max_freq", "$CPU$it/scaling_available_frequencies") } +
  Triple("GPU", "$GPU/scaling_max_freq", "$GPU/available_frequencies")).mapNotNull { (n, f, a) ->
    val o = cat(a).split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }.sorted()
    if (o.isEmpty()) null else Ctl(n, f, o, cat(f).toLongOrNull() ?: o.last()) }
fun preset(frac: Double) = freqs().joinToString("; ") { "echo ${it.opts[((it.opts.size - 1) * frac).toInt()]} > ${it.path}" }

// Centers in the whole window, regardless of where it is called from
@Composable fun Loader() = androidx.compose.ui.window.Popup(popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
  override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
    IntOffset((windowSize.width - popupContentSize.width) / 2, (windowSize.height - popupContentSize.height) / 2)
}) { LoadingIndicator(Modifier.size(96.dp)) }

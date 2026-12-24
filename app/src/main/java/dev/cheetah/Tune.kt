@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.cheetah
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

data class Node(val group: String, val path: String, val value: String, val opts: List<String>)

// One root call lists every node that exists, as group|path|value|options
private val SCAN = """
e(){ [ -e "§2" ] || return; v=§(cat "§2" 2>/dev/null | tr '\n' ' '); o=§([ -n "§3" ] && cat "§3" 2>/dev/null | tr '\n' ' '); echo "§1|§2|§v|§o"; }
for p in /sys/devices/system/cpu/cpufreq/policy*; do for f in scaling_min_freq scaling_max_freq; do e CPU §p/§f §p/scaling_available_frequencies; done; e CPU §p/scaling_governor §p/scaling_available_governors; for f in §p/sched_pixel/* §p/schedutil/* §p/conservative/*; do e Governor §f; done; done
for c in 1 2 3 4 5 6 7; do e Cores /sys/devices/system/cpu/cpu§c/online; done
g=/sys/devices/platform/28000000.mali
for f in scaling_min_freq scaling_max_freq; do e GPU §g/§f §g/available_frequencies; done; e GPU §g/power_policy
for d in /sys/class/devfreq/*; do for f in min_freq max_freq; do e Buses §d/§f §d/available_frequencies; done; e Buses §d/governor §d/available_governors; done
for f in swappiness vfs_cache_pressure dirty_ratio dirty_background_ratio dirty_expire_centisecs dirty_writeback_centisecs page-cluster min_free_kbytes watermark_scale_factor compaction_proactiveness stat_interval overcommit_memory; do e Memory /proc/sys/vm/§f; done
for f in comp_algorithm disksize; do e Memory /sys/block/zram0/§f; done
for q in /sys/block/sd?/queue; do for f in scheduler read_ahead_kb nr_requests iostats rq_affinity nomerges add_random; do e Storage §q/§f; done; done
for f in /proc/sys/kernel/sched_* ; do e Scheduler §f; done
for f in /dev/cpuset/*/cpus /dev/cpuctl/*/cpu.uclamp.min /dev/cpuctl/*/cpu.uclamp.max; do e Cpusets §f; done
e Network /proc/sys/net/ipv4/tcp_congestion_control /proc/sys/net/ipv4/tcp_available_congestion_control
for f in tcp_ecn tcp_fastopen tcp_sack tcp_timestamps tcp_slow_start_after_idle tcp_mtu_probing; do e Network /proc/sys/net/ipv4/§f; done
for f in charge_start_level charge_stop_level; do e Charging /sys/devices/platform/google,charger/§f; done
e Display /sys/class/backlight/panel0-backlight/hbm_mode
e Display /sys/class/backlight/panel0-backlight/local_hbm_mode
""".replace('§', '$')

fun scan(): List<Node> = su(SCAN).lines().mapNotNull { l ->
  val p = l.split('|'); if (p.size < 4) return@mapNotNull null
  var value = p[2].trim()
  var opts = p[3].split(' ').filter { it.isNotBlank() }
  // files such as scheduler and comp_algorithm mark the active choice as [name]
  Regex("\\[(.+?)]").find(value)?.let { m -> opts = value.replace("[", "").replace("]", "").split(' ').filter { it.isNotBlank() }; value = m.groupValues[1] }
  Node(p[0], p[1], value, opts)
}
fun safe(v: String) = v.filter { it.isLetterOrDigit() || it in " _-.," }
fun write(path: String, v: String) = "echo '${safe(v)}' > '$path'"
fun label(path: String) = path.split('/').filter { it.isNotBlank() }.takeLast(3).joinToString(" / ")

@Composable fun Tune(ask: (String) -> Unit) {
  val c = LocalContext.current
  val p = remember { c.getSharedPreferences("app", Context.MODE_PRIVATE) }
  var nodes by remember { mutableStateOf<List<Node>?>(null) }
  var reload by remember { mutableIntStateOf(0) }
  var group by remember { mutableStateOf("Profiles") }
  var q by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var profiles by remember { mutableStateOf(p.getStringSet("profiles", emptySet())!!.toList()) }
  LaunchedEffect(reload) {
    nodes = null
    val n = withContext(Dispatchers.IO) { scan() }
    if (!p.contains("orig")) p.edit().putString("orig", n.filter { it.value.isNotEmpty() }.joinToString("\n") { write(it.path, it.value) }).apply()
    nodes = n
  }
  val all = nodes ?: return Loader()
  val orig = p.getString("orig", "")!!.lines()
  fun changed() = all.filter { it.value.isNotEmpty() }.map { write(it.path, it.value) }.filter { it !in orig }.joinToString("\n")
  OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Search all ${all.size} settings") }, singleLine = true)
  Chips(listOf("Profiles", "Display") + all.map { it.group }.distinct().filter { it != "Display" }, group) { group = it; q = "" }
  FilledTonalButton({ reload++ }, ButtonDefaults.shapes()) { Text("Refresh values") }
  if (q.isEmpty() && group == "Profiles") {
    Panel("Preset profiles") {
      OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, singleLine = true)
      Button({ val n = safe(name).trim(); if (n.isNotEmpty()) { p.edit().putString("profile_$n", changed()).apply(); profiles = (profiles + n).distinct(); p.edit().putStringSet("profiles", profiles.toSet()).apply() } }, ButtonDefaults.shapes()) { Text("Save current changes") }
      profiles.forEach { n -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ ask(p.getString("profile_$n", "")!!.ifBlank { "echo Profile has no changes" }) }) { Text("Apply $n") }
        TextButton({ profiles = profiles - n; p.edit().remove("profile_$n").putStringSet("profiles", profiles.toSet()).apply() }) { Text("Delete") } } } }
    Panel("Boot settings") {
      Text("Saves your current changes as a Magisk boot script, applied 60 seconds after startup.")
      Button({ ask("cat > /data/adb/service.d/cheetah.sh <<'EOF'\n#!/system/bin/sh\nsleep 60\n${changed()}\nEOF\nchmod 755 /data/adb/service.d/cheetah.sh") }, ButtonDefaults.shapes()) { Text("Apply at boot") }
      OutlinedButton({ ask("rm -f /data/adb/service.d/cheetah.sh") }, ButtonDefaults.shapes()) { Text("Remove boot script") } }
    Panel("Restore settings") {
      Text("Writes back the values seen the first time this screen opened.")
      Button({ ask(orig.joinToString("\n") + "\n" + orig.joinToString("\n")) }, ButtonDefaults.shapes()) { Text("Restore") } }
  }
  if (q.isEmpty() && group == "Display") Panel("Display and animation") {
    Text("Peak refresh rate"); Chips(listOf("60", "90", "120"), "") { ask("settings put system peak_refresh_rate $it") }
    Text("Resolution"); Chips(listOf("720x1560", "1080x2340", "1440x3120", "reset"), "") { ask("wm size $it") }
    Text("Density"); Chips(listOf("420", "480", "560", "reset"), "") { ask("wm density $it") }
    Text("Animation speed"); Chips(listOf("0", "0.5", "1", "1.5"), "") { v -> ask(listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale").joinToString("; ") { "settings put global $it $v" }) } }
  all.filter { if (q.isEmpty()) it.group == group else it.path.contains(q, true) }.take(60).forEach { n -> key(n.path, reload) {
    Panel(label(n.path)) {
      Text(n.value.ifEmpty { "(empty)" }, style = MaterialTheme.typography.headlineSmall)
      var v by remember { mutableStateOf(n.value) }
      val nums = n.opts.mapNotNull { it.toLongOrNull() }.sorted()
      when {
        nums.size > 2 -> {
          var i by remember { mutableFloatStateOf(nums.indexOf(n.value.toLongOrNull()).coerceAtLeast(0).toFloat()) }
          val pick = nums[i.toInt().coerceIn(0, nums.lastIndex)]
          Slider(i, { i = it }, valueRange = 0f..nums.lastIndex.toFloat(), steps = nums.size - 2)
          Button({ ask(write(n.path, "$pick")) }, ButtonDefaults.shapes()) { Text("Set $pick") } }
        n.opts.isNotEmpty() -> Chips(n.opts, n.value) { ask(write(n.path, it)) }
        n.group == "Cores" -> Switch(n.value == "1", { ask(write(n.path, if (it) "1" else "0")) })
        else -> {
          OutlinedTextField(v, { v = it }, label = { Text("New value") }, singleLine = true)
          Button({ ask(write(n.path, v)) }, ButtonDefaults.shapes()) { Text("Apply") } }
      }
      Text(n.path, style = MaterialTheme.typography.bodySmall)
    } } }
}

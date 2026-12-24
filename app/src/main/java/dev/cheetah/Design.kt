@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package dev.cheetah
import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

var themeName by mutableStateOf("Dynamic")
@Composable fun scheme(c: Context): ColorScheme {
  val dark = isSystemInDarkTheme()
  val dyn = if (dark) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c)
  return when (themeName) {
    "AMOLED" -> dynamicDarkColorScheme(c).copy(background = Color.Black, surface = Color.Black, surfaceContainerLow = Color(0xFF0E0E10))
    "Lime" -> darkColorScheme(primary = Color(0xFFC6FF4D), onPrimary = Color(0xFF182600), secondary = Color(0xFF6EF2C4), tertiary = Color(0xFFFFE45C))
    "Rose" -> darkColorScheme(primary = Color(0xFFFFB0C8), onPrimary = Color(0xFF5E1133), secondary = Color(0xFFD0BCFF), tertiary = Color(0xFFFFB68C))
    else -> dyn }
}
val bouncy = spring<Float>(0.45f, 250f)
@Composable fun NavIcon(i: Int, on: Boolean) {
  val s by animateFloatAsState(if (on) 1.3f else 1f, spring(0.3f, 300f), label = "")
  val r by animateFloatAsState(if (on) 360f else 0f, spring(0.6f, 120f), label = "")
  Icon(listOf(Icons.Rounded.Home, Icons.Rounded.Tune, Icons.Rounded.MonitorHeart, Icons.Rounded.BugReport, Icons.Rounded.Terminal)[i], null, Modifier.scale(s).rotate(r))
}
@Composable fun Slide(tab: Int, body: @Composable (Int) -> Unit) = AnimatedContent(tab, transitionSpec = {
  val dir = if (targetState > initialState) 1 else -1
  (slideInHorizontally(spring(0.7f, 300f)) { it * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
}, label = "") { body(it) }

@Composable fun Panel(title: String, body: @Composable ColumnScope.() -> Unit) {
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { shown = true }
  val k by animateFloatAsState(if (shown) 1f else 0.85f, bouncy, label = "")
  val icon = when {
    "Battery" in title -> Icons.Rounded.BatteryFull
    "Memory" in title || "CPU" in title || "GPU" in title -> Icons.Rounded.Memory
    "Storage" in title -> Icons.Rounded.Storage
    "Thermal" in title -> Icons.Rounded.Thermostat
    "Display" in title -> Icons.Rounded.Smartphone
    "Preset" in title -> Icons.Rounded.Bolt
    "Setting" in title -> Icons.Rounded.Settings
    "Root" in title -> Icons.Rounded.Lock
    "phone" in title -> Icons.Rounded.Info
    else -> Icons.Rounded.BugReport }
  val shape = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Flower)[(title.hashCode() and 0x7fffffff) % 4].toShape()
  ElevatedCard(Modifier.fillMaxWidth().scale(k).animateContentSize(spring(0.6f)), shape = MaterialTheme.shapes.extraLarge) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(48.dp).clip(shape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black) }
      body() } }
}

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

private data class Page(val title: String, val text: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
@Composable fun Onboarding(done: () -> Unit) {
  val pages = listOf(
    Page("Private build", "THIS IS A PRIVATE DEV BUILD, DO NOT RELEASE TO THE PUBLIC", Icons.Rounded.Lock),
    Page("Meet Cheetah", "One app for your Pixel 7 Pro: tune it, check its health and dig into its insides.", Icons.Rounded.RocketLaunch),
    Page("Tune it", "Tap a preset or open Advanced sliders for CPU, GPU and display.", Icons.Rounded.Tune),
    Page("Check its pulse", "Battery, memory, storage, live clocks and thermals.", Icons.Rounded.MonitorHeart),
    Page("Catch crashes", "Read traces and try fixes. Fixes ask before they run.", Icons.Rounded.BugReport),
    Page("Go raw", "Developer mode: properties, logs, files and a root shell.", Icons.Rounded.Terminal))
  val s = rememberPagerState { pages.size }; val scope = rememberCoroutineScope()
  val t = rememberInfiniteTransition(label = "")
  val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "")
  val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "")
  val col = MaterialTheme.colorScheme
  val accent = listOf(col.error, col.primary, col.tertiary, col.secondary)[s.currentPage % 4]
  val bg by animateColorAsState(accent.copy(alpha = 0.22f), tween(600), label = "")
  val shapes = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Heart, MaterialShapes.SoftBurst, MaterialShapes.Flower)
  Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bg, col.surface))).safeDrawingPadding()) {
    HorizontalPager(s, Modifier.weight(1f)) { i ->
      val off = (s.currentPage - i) + s.currentPageOffsetFraction
      val pop by animateFloatAsState(if (s.settledPage == i) 1f else 0.4f, spring(0.35f, 160f), label = "")
      Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
          val w = maxWidth; val h = maxHeight
          listOf(0f to 0f, 0.76f to 0.06f, 0.04f to 0.78f, 0.72f to 0.74f, 0.4f to 0f).forEachIndexed { n, (x, y) ->
            val dir = if (n % 2 == 0) 1 else -1
            Box(Modifier.offset(w * x + (off * 90 * (n + 1)).dp, h * y + (40 * a * dir).dp).rotate(spin * dir).size((44 + n * 9).dp)
              .clip(shapes[(n + i) % shapes.size].toShape()).background(listOf(col.primary, col.secondary, col.tertiary)[n % 3])) }
          Box(Modifier.align(Alignment.Center).scale(pop * (0.94f + 0.1f * a)), Alignment.Center) {
            Box(Modifier.size(230.dp).rotate(spin).clip(shapes[i % shapes.size].toShape()).background(col.primaryContainer))
            Icon(pages[i].icon, null, Modifier.size(100.dp).rotate(-12 + 24 * a), tint = col.onPrimaryContainer) }
        }
        Text(pages[i].title, Modifier.offset(x = (-off * 200).dp), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Black)
        Text(pages[i].text, Modifier.offset(x = (-off * 340).dp), style = MaterialTheme.typography.titleLarge)
      }
    }
    Row(Modifier.padding(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(pages.size) { val w by animateDpAsState(if (it == s.currentPage) 30.dp else 10.dp, spring(0.4f), label = "")
        Box(Modifier.size(w.coerceAtLeast(4.dp), 10.dp).clip(MaterialTheme.shapes.large).background(if (it == s.currentPage) col.primary else col.outlineVariant)) }
      Spacer(Modifier.weight(1f))
      Button({ if (s.currentPage < pages.lastIndex) scope.launch { s.animateScrollToPage(s.currentPage + 1) } else done() }, ButtonDefaults.shapes(), Modifier.height(64.dp)) {
        Text(if (s.currentPage == 0) "I understand" else if (s.currentPage == pages.lastIndex) "Get started" else "Next") }
    }
  }
}

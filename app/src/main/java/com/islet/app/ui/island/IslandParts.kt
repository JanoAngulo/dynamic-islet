package com.islet.app.ui.island

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.islet.app.data.Event
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.island.AudioBars
import com.islet.app.island.CallItem
import com.islet.app.island.EventItem
import com.islet.app.island.IslandItem
import com.islet.app.island.LiveItem
import com.islet.app.island.LiveKind
import com.islet.app.island.MediaItem
import com.islet.app.island.NotifItem
import com.islet.app.ui.components.Glyphs
import kotlinx.coroutines.delay
import android.graphics.Bitmap

val IOSGreen = Color(0xFF34C759)
val IOSRed = Color(0xFFFF3B30)
val IOSOrange = Color(0xFFFF9F0A)
val IOSBlue = Color(0xFF0A84FF)

@Composable
fun rememberNow(active: Boolean, period: Long = 500): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, period) {
        while (active) { now = System.currentTimeMillis(); delay(period) }
    }
    return now
}

fun formatClock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun IslandItem.accentColor(): Color = accent?.let { Color(it) } ?: when (this) {
    is CallItem -> IOSGreen
    is LiveItem -> when (kind) { LiveKind.RECORDER -> IOSRed; LiveKind.NAVIGATION -> IOSBlue; else -> IOSOrange }
    else -> Color.White
}

fun eventGlyph(e: EventItem): ImageVector = when (e.event) {
    Event.CHARGING, Event.FULL -> Glyphs.Bolt
    Event.LOW -> Glyphs.Battery
    Event.POWER_SAVE -> Glyphs.Leaf
    Event.BLUETOOTH -> Glyphs.Bluetooth
    Event.INTERNET -> Glyphs.Wifi
    Event.AIRPLANE -> Glyphs.Airplane
    Event.RINGER -> when (e.title) { "Silent" -> Glyphs.Silent; "Vibrate" -> Glyphs.Vibrate; else -> Glyphs.Speaker }
}

fun liveGlyph(k: LiveKind): ImageVector = when (k) {
    LiveKind.TIMER, LiveKind.STOPWATCH -> Glyphs.Timer
    LiveKind.RECORDER -> Glyphs.Mic
    LiveKind.NAVIGATION -> Glyphs.Navigation
}

/** Remaining / elapsed time text for a live activity. */
fun LiveItem.clockText(now: Long): String = when {
    base == null -> text.ifBlank { kind.label }
    countDown -> formatClock(base - now)
    else -> formatClock(now - base)
}

@Composable
fun BitmapImage(b: Bitmap?, size: Dp, shape: androidx.compose.ui.graphics.Shape = CircleShape, fallback: @Composable () -> Unit = {}) {
    if (b == null) { Box(Modifier.size(size), contentAlignment = Alignment.Center) { fallback() }; return }
    val img = remember(b) { b.asImageBitmap() }
    Image(img, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
}

@Composable
fun GlyphCircle(icon: ImageVector, tint: Color, size: Dp, bg: Color = tint.copy(alpha = 0.2f)) {
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.58f))
    }
}

/** The leading visual of an item (avatar, cover, glyph). */
@Composable
fun Leading(item: IslandItem, size: Dp) {
    val ctx = LocalContext.current
    when (item) {
        is NotifItem -> when (Prefs[K.iconSource]) {
            2 -> {
                val d = remember(item.smallIcon) { item.smallIcon?.loadDrawable(ctx) }
                Box(Modifier.size(size).clip(CircleShape).background(item.accentColor().copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    if (d != null) Icon(remember(d) { androidx.compose.ui.graphics.painter.BitmapPainter(com.islet.app.island.Images.run { d.toBitmapSafe(64) }.asImageBitmap()) }, null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
                }
            }
            1 -> BitmapImage(item.appIcon, size)
            else -> BitmapImage(item.avatar ?: item.appIcon, size)
        }
        is MediaItem -> BitmapImage(item.art ?: item.appIcon, size, RoundedCornerShape(size * 0.24f))
        is CallItem -> if (item.photo != null) BitmapImage(item.photo, size) else GlyphCircle(Glyphs.Phone, IOSGreen, size)
        is LiveItem -> GlyphCircle(liveGlyph(item.kind), item.accentColor(), size)
        is EventItem -> GlyphCircle(eventGlyph(item), item.accentColor(), size)
    }
}

/** Music visualizer. Uses live FFT when available, otherwise a gentle synthetic animation. */
@Composable
fun Bars(color: Color, playing: Boolean, modifier: Modifier = Modifier, bars: Int = AudioBars.BARS) {
    val live by AudioBars.bars.collectAsState()
    val multi = Prefs[K.visualizerColor] == 1
    val white = Prefs[K.visualizerColor] == 2
    val t = rememberInfiniteTransition(label = "bars")
    val phase by t.animateFloat(0f, 6.283f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "phase")
    val palette = listOf(Color(0xFFFF2D55), Color(0xFFFF9F0A), Color(0xFFFFD60A), IOSGreen, Color(0xFF64D2FF), Color(0xFFBF5AF2))
    Canvas(modifier) {
        val gap = size.width / (bars * 2.2f)
        val bw = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val v = when {
                !playing -> 0.12f
                AudioBars.available -> live.getOrElse(i) { 0f }.coerceAtLeast(0.12f)
                else -> (0.35f + 0.3f * kotlin.math.sin(phase * (1 + i * 0.37f) + i)).coerceIn(0.12f, 1f)
            }
            val h = size.height * v
            val c = when { white -> Color.White; multi -> palette[i % palette.size]; else -> color }
            drawRoundRect(c, Offset(i * (bw + gap), (size.height - h) / 2), Size(bw, h), CornerRadius(bw / 2, bw / 2))
        }
    }
}

@Composable
fun RoundButton(icon: ImageVector, bg: Color, tint: Color = Color.White, size: Dp = 52.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.46f)) }
}

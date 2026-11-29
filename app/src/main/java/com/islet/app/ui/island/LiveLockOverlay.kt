package com.islet.app.ui.island

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.island.IslandController
import com.islet.app.island.IslandItem
import com.islet.app.island.LiveItem
import com.islet.app.island.MediaItem
import com.islet.app.service.Geometry
import com.islet.app.ui.components.Glyphs
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * Lockscreen live activities: music, timers, recorder and navigation as a pill near the bottom
 * of the lockscreen. Tap expands; pull up = next; swipe down = hide until screen on;
 * expanded swipe sideways = remove; tap outside = collapse.
 */
@Composable
fun LiveLockOverlay(geometry: StateFlow<Geometry>, onTouchable: (Boolean) -> Unit, onPlacement: (y: Int) -> Unit) {
    val geo by geometry.collectAsState()
    val ui by IslandController.ui.collectAsState()
    val env by IslandController.env.collectAsState()
    val v by Prefs.version.collectAsState()
    val density = LocalDensity.current

    val items = androidx.compose.runtime.remember(ui, v) { IslandController.liveLockItems() }
    val show = env.locked && env.screenOn && !ui.liveLockHidden && items.isNotEmpty() && Prefs[K.enabled]
    val item = items.getOrNull(ui.liveLockIndex.mod(items.size.coerceAtLeast(1)))

    val auto = Prefs[K.llAuto]
    val bottom = if (auto) 34 else Prefs[K.llBottom]
    val widthPct = if (auto) 58 else Prefs[K.llWidth]
    val height = (if (auto) 54 else Prefs[K.llHeight]).dp
    val screenW = with(density) { geo.screenWidth.toDp() }
    val expanded = ui.liveLockExpanded
    val width = if (expanded) screenW - 24.dp else screenW * (widthPct / 100f)

    LaunchedEffect(show) { onTouchable(show) }
    LaunchedEffect(bottom) { with(density) { onPlacement(bottom.dp.roundToPx()) } }

    AnimatedVisibility(show && item != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
        val it0 = item ?: return@AnimatedVisibility
        Box(
            Modifier
                .clip(RoundedCornerShape(if (expanded) 28.dp else height / 2))
                .background(Color(0xE6000000))
                .pointerInput(it0, expanded) {
                    detectTapGestures(onTap = { if (!expanded) IslandController.liveLockExpand(true) else IslandController.open(it0) })
                }
                .pointerInput(it0, expanded) {
                    var dx = 0f
                    var dy = 0f
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDrag = { c, d -> c.consume(); dx += d.x; dy += d.y },
                        onDragEnd = {
                            val t = 40.dp.toPx()
                            when {
                                expanded && abs(dx) > t && abs(dx) > abs(dy) -> { IslandController.clear(it0); IslandController.liveLockExpand(false) }
                                dy < -t -> IslandController.liveLockNext()
                                dy > t -> IslandController.liveLockHide()
                            }
                        },
                    )
                }
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f)),
        ) {
            if (expanded) LiveLockBig(it0, width) else LiveLockPill(it0, width, height, items.size)
        }
    }
}

@Composable
private fun LiveLockPill(item: IslandItem, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, count: Int) {
    val now = rememberNow(item is LiveItem || (item is MediaItem && item.playing))
    Row(
        Modifier.width(width).height(height).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Leading(item, height - 14.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            val line = when (item) {
                is MediaItem -> item.title
                is LiveItem -> item.title
                else -> ""
            }
            val sub = when (item) {
                is MediaItem -> item.artist
                is LiveItem -> item.clockText(now)
                else -> ""
            }
            Text(line, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, color = item.accentColor().copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when (item) {
            is MediaItem -> {
                val tc = item.controller?.transportControls
                PillButton(if (item.playing) Glyphs.Pause else Glyphs.Play) { if (item.playing) tc?.pause() else tc?.play() }
                PillButton(Glyphs.Next) { tc?.skipToNext() }
            }
            is LiveItem -> if (item.kind == com.islet.app.island.LiveKind.RECORDER) Box(Modifier.size(10.dp).clip(CircleShape).background(IOSRed))
            else -> Unit
        }
        if (count > 1) {
            Spacer(Modifier.width(6.dp))
            Text("$count", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp)
        }
        Spacer(Modifier.width(6.dp))
    }
}

@Composable
private fun PillButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun LiveLockBig(item: IslandItem, width: androidx.compose.ui.unit.Dp) {
    val now = rememberNow(true, 250)
    Column(Modifier.width(width).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Leading(item, 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                when (item) {
                    is MediaItem -> {
                        Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1)
                    }
                    is LiveItem -> {
                        Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (item.text.isNotBlank()) Text(item.text, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 2)
                    }
                    else -> Unit
                }
            }
            if (item is LiveItem && item.base != null) {
                Text(item.clockText(now), color = item.accentColor(), style = TextStyle(fontFeatureSettings = "tnum", fontSize = 28.sp, fontWeight = FontWeight.Light))
            }
        }
        if (item is MediaItem) {
            val pos = item.livePosition(now)
            if (item.duration > 0) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatClock(pos), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    com.islet.app.ui.components.OneSlider(
                        (pos.toFloat() / item.duration).coerceIn(0f, 1f),
                        { item.controller?.transportControls?.seekTo((it * item.duration).toLong()) },
                        Modifier.weight(1f).padding(horizontal = 10.dp),
                        active = Color.White, inactive = Color.White.copy(alpha = 0.25f), thumb = 0.dp, track = 6.dp,
                    )
                    Text("-" + formatClock(item.duration - pos), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                }
            }
            val tc = item.controller?.transportControls
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                PillButton(Glyphs.Prev) { tc?.skipToPrevious() }
                PillButton(if (item.playing) Glyphs.Pause else Glyphs.Play) { if (item.playing) tc?.pause() else tc?.play() }
                PillButton(Glyphs.Next) { tc?.skipToNext() }
            }
        }
        if (item is LiveItem && item.actions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item.actions.forEach { a ->
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).clickable { IslandController.fire(a) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(a.title, color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

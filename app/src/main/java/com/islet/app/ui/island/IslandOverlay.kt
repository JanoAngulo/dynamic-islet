package com.islet.app.ui.island

import android.view.Gravity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.data.TapAction
import com.islet.app.island.CallItem
import com.islet.app.island.CallState
import com.islet.app.island.EventItem
import com.islet.app.island.Images
import com.islet.app.island.IslandController
import com.islet.app.island.IslandItem
import com.islet.app.island.IslandUi
import com.islet.app.island.LiveItem
import com.islet.app.island.ItemAction
import com.islet.app.island.MediaItem
import com.islet.app.island.NotifItem
import com.islet.app.island.QuickApp
import com.islet.app.service.Geometry
import com.islet.app.service.IslandAccessibilityService
import com.islet.app.ui.components.Glyphs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.min

/** Sizes of the island in dp, derived from the camera cutout and the size settings. */
data class IslandDims(
    val height: Dp,
    val cutGap: Dp,
    val sideWidth: Dp,
    val idleWidth: Dp,
    val expandedWidth: Dp,
    val roundFrac: Float,
    val leftAligned: Boolean,
) {
    val compactWidth get() = cutGap + sideWidth * 2
}

@Composable
fun rememberDims(geo: Geometry, expanded: Boolean): IslandDims {
    val d = LocalDensity.current
    val v by Prefs.version.collectAsState()
    return remember(geo, v, expanded, d) {
        with(d) {
            val cut = geo.cutout
            val hole = cut?.let { min(it.width(), it.height()).toDp() } ?: 0.dp
            val h = maxOf(hole + 10.dp, 32.dp) + Prefs[K.sizeY].toDp()
            val gap = if (cut != null) hole + 8.dp else 12.dp
            val side = h * 1.55f + (Prefs[K.sizeX] / 2).toDp()
            val screenW = geo.screenWidth.toDp()
            IslandDims(
                height = h,
                cutGap = gap,
                sideWidth = side.coerceAtLeast(h * 0.8f),
                idleWidth = maxOf(h, gap + 12.dp) + (Prefs[K.sizeX] / 4).toDp(),
                expandedWidth = (screenW * (Prefs[K.maxWidth] / 100f) - 20.dp).coerceAtMost(480.dp),
                roundFrac = Prefs[K.rounding] / 100f,
                leftAligned = Prefs[K.alignment] == 1 && cut != null && !expanded,
            )
        }
    }
}

/** Root composable of the island overlay window. */
@Composable
fun IslandOverlay(
    geometry: StateFlow<Geometry>,
    onTouchable: (Boolean) -> Unit,
    onFocusable: (Boolean) -> Unit,
    onPlacement: (gravity: Int, x: Int, y: Int) -> Unit,
    onWindowBig: (big: Boolean, fullWidth: Boolean) -> Unit = { _, _ -> },
    /** Limits touches to a rect in window pixels (null = whole window). Returns false when unsupported. */
    onTouchRegion: (android.graphics.Rect?) -> Boolean = { false },
) {
    val geo by geometry.collectAsState()
    val ui by IslandController.ui.collectAsState()
    val env by IslandController.env.collectAsState()
    val v by Prefs.version.collectAsState()
    val density = LocalDensity.current

    // A wrap-content window is re-centred by the system every frame while the pill animates, and the move
    // lands before the matching frame is drawn, so a shrinking pill drifts sideways. When touches can be
    // limited to the pill, the window instead stays full width and never moves; the pill is placed inside it.
    val fullWidth = remember { onTouchRegion(null) }

    val focus = remember(ui, env, v) { IslandController.focused(ui) }
    val second = remember(ui, env, v) { IslandController.secondary(ui) }
    val envOk = Prefs[K.enabled] && env.screenOn &&
        !(env.shadeOpen && Prefs[K.hideWithShade]) &&
        !(env.locked && !Prefs[K.showOnLockscreen]) &&
        !(env.landscape && Prefs[K.landscapeMode] == 0)
    val show = envOk && (focus != null || Prefs[K.showAlways] || ui.quickAppsOpen || ui.positionPreview)
    val dims = rememberDims(geo, ui.expanded || ui.quickAppsOpen)

    LaunchedEffect(show) { onTouchable(show) }
    // The window must already be focusable when the reply field is tapped, or the keyboard won't open
    val wantsKeyboard = ui.expanded && focus is NotifItem && focus.reply != null && Prefs[K.inlineReply]
    LaunchedEffect(wantsKeyboard) { onFocusable(wantsKeyboard) }

    // Placement: centred on the camera (or top centre in landscape "top" mode / no cutout)
    val cut = geo.cutout
    val topMode = env.landscape && Prefs[K.landscapeMode] == 2
    val leftAligned = dims.leftAligned && cut != null
    val placeX = with(density) {
        if (leftAligned) (cut!!.centerX() - dims.cutGap.roundToPx() / 2 - 6.dp.roundToPx()).coerceAtLeast(0) + Prefs[K.offsetX]
        else (if (cut != null && !topMode) cut.centerX() - geo.screenWidth / 2 else 0) + Prefs[K.offsetX]
    }
    LaunchedEffect(geo, dims, v, env.landscape) {
        with(density) {
            val h = dims.height.roundToPx()
            val baseY = when {
                Prefs[K.notchStyle] -> 0
                cut == null || topMode -> ((geo.statusBarHeight - h) / 2).coerceAtLeast(4.dp.roundToPx())
                else -> ((cut.height() - h) / 2).coerceAtLeast(2.dp.roundToPx())
            }
            val y = baseY + Prefs[K.offsetY]
            when {
                fullWidth -> onPlacement(Gravity.TOP or Gravity.LEFT, 0, y)
                leftAligned -> onPlacement(Gravity.TOP or Gravity.LEFT, placeX, y)
                else -> onPlacement(Gravity.TOP or Gravity.CENTER_HORIZONTAL, placeX, y)
            }
        }
    }

    // A wrap-content window resizes a few frames behind animated content, which clips the card.
    // While expanded, the window is made full width and tall up front; it shrinks back after collapsing.
    val big = show && (ui.expanded || ui.quickAppsOpen)
    var windowBig by remember { mutableStateOf(false) }
    val animating = remember { mutableStateOf(false) }
    LaunchedEffect(big) {
        if (big) windowBig = true
        else {
            // let the collapse start, then keep the big window until the size animation has really finished
            kotlinx.coroutines.delay(48)
            kotlinx.coroutines.withTimeoutOrNull(1200) {
                androidx.compose.runtime.snapshotFlow { animating.value }.first { !it }
            }
            kotlinx.coroutines.delay(32)
            windowBig = false
        }
    }
    LaunchedEffect(windowBig) { onWindowBig(windowBig, fullWidth) }

    // Full-width mode: only the pill takes touches; the rest of the status bar stays usable underneath.
    // While the window is big, the whole window is touchable so taps around the card collapse it.
    var pillBounds by remember { mutableStateOf<android.graphics.Rect?>(null) }
    if (fullWidth) {
        val region = if (windowBig) null else pillBounds ?: android.graphics.Rect()
        LaunchedEffect(region) { onTouchRegion(region) }
    }

    Box(
        when {
            windowBig -> Modifier.fillMaxSize().pointerInput(Unit) {
                // taps on the empty area around the card behave like touching outside
                detectTapGestures { if (Prefs[K.collapseOutside]) IslandController.collapse() }
            }
            fullWidth -> Modifier.fillMaxWidth()
            else -> Modifier
        },
        contentAlignment = if (fullWidth && leftAligned) Alignment.TopStart else Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = show,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.6f),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.6f),
            modifier = if (!fullWidth) Modifier else Modifier
                .offset { androidx.compose.ui.unit.IntOffset(placeX, 0) }
                .onGloballyPositioned { c ->
                    val b = c.boundsInWindow()
                    pillBounds = android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                },
        ) {
            IslandSurface(ui, focus, second, dims, interactive = true, onFocusable = onFocusable, onAnimating = { animating.value = it })
        }
    }
}

/** The island itself. Also used for the in-app preview with interactive = false. */
@Composable
fun IslandSurface(
    ui: IslandUi,
    focus: IslandItem?,
    second: IslandItem?,
    dims: IslandDims,
    interactive: Boolean,
    onFocusable: (Boolean) -> Unit = {},
    onAnimating: (Boolean) -> Unit = {},
) {
    val expanded = ui.expanded && focus != null
    val premium = Prefs[K.premiumAnim]
    val fast = Prefs[K.fastAnim]
    // Growing gets a little bounce (premium); shrinking is smooth so the card doesn't wobble while closing
    val growSpec = spring<androidx.compose.ui.unit.IntSize>(
        dampingRatio = if (premium) 0.74f else Spring.DampingRatioNoBouncy,
        stiffness = if (fast) 600f else if (premium) 340f else Spring.StiffnessMediumLow,
    )
    val shrinkSpec = spring<androidx.compose.ui.unit.IntSize>(
        dampingRatio = 0.92f,
        stiffness = if (fast) 700f else 420f,
    )

    // Colours
    val accent = focus?.accentColor() ?: Color.White
    val autoColor = Prefs[K.autoColor]
    val bg = when {
        (autoColor == 3 || autoColor == 4) && focus?.accent != null -> Color(focus.accent!!).copy(alpha = 1f).let { lerpDark(it) }
        else -> Color(Prefs[K.defaultColor])
    }
    val fg = if (bg.luminance() > 0.5f) Color.Black else Color.White
    val border = when (autoColor) {
        1 -> Color(0xFF3A3A3C)
        2 -> focus?.accent?.let { Color(it) }
        else -> null
    }

    // Glow on new notification + "special effect" pop
    val glow = remember { Animatable(0f) }
    LaunchedEffect(ui.glowTick) {
        if (ui.glowTick > 0 && Prefs[K.glowEffect] != 0) {
            glow.snapTo(1f); glow.animateTo(0f, tween(1400))
        }
    }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(ui.popTick) {
        if (ui.popTick > 0 && Prefs[K.popEffect]) {
            pop.snapTo(0.82f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
        }
    }
    val glowColor = ui.glowColor?.let { Color(it) } ?: accent
    val notch = Prefs[K.notchStyle]

    val big = expanded || ui.quickAppsOpen
    val radius by androidx.compose.animation.core.animateDpAsState(
        if (big) (10 + 26 * dims.roundFrac).dp else dims.height / 2 * dims.roundFrac,
        spring(dampingRatio = 0.92f, stiffness = if (fast) 700f else 420f), label = "radius",
    )
    val shape: Shape = if (notch) RoundedCornerShape(0.dp, 0.dp, radius, radius) else RoundedCornerShape(radius)

    val state = when {
        ui.quickAppsOpen -> "quick"
        focus == null -> "idle"
        expanded -> "x:${focus.id}"
        else -> "c:${focus.id}"
    }
    // One transition drives both the content cross-fade and the size change (no competing size animations)
    val transition = androidx.compose.animation.core.updateTransition(state, label = "island")
    val running = transition.isRunning || transition.currentState != transition.targetState
    LaunchedEffect(running) { onAnimating(running) }

    Row(verticalAlignment = Alignment.Top) {
        // Mirror spacer keeps the main pill centred over the camera while the second bubble is visible.
        // It only appears once the island has settled, so nothing shifts mid-animation.
        val showSecond = second != null && !big && !running && !dims.leftAligned
        AnimatedVisibility(showSecond, enter = fadeIn(tween(180)), exit = fadeOut(tween(90))) {
            Spacer(Modifier.width(dims.height + 6.dp))
        }

        Box(
            Modifier
                .scale(pop.value)
                .clip(shape)
                .background(if (Prefs[K.glowEffect] == 1) lerpColor(bg, glowColor, glow.value * 0.55f) else bg)
                .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
                // Position & size screen: outline the pill so its edges show against a dark status bar
                .then(if (interactive && ui.positionPreview && !big) Modifier.border(2.dp, Color(0xFF0A84FF), shape) else Modifier)
                .then(if (Prefs[K.glowEffect] == 2 && glow.value > 0f) Modifier.border(2.dp, glowColor.copy(alpha = glow.value), shape) else Modifier)
                .then(if (interactive) Modifier.islandGestures(focus, expanded, ui.quickAppsOpen) else Modifier),
        ) {
            transition.AnimatedContent(
                transitionSpec = {
                    val growing = targetState.startsWith("x:") || targetState == "quick"
                    val enter = if (growing) fadeIn(tween(200, 70)) + scaleIn(tween(260, 40), initialScale = 0.94f) else fadeIn(tween(160, 60))
                    val exit = fadeOut(tween(if (growing) 70 else 110))
                    (enter togetherWith exit).using(
                        androidx.compose.animation.SizeTransform(clip = true) { _, _ -> if (growing) growSpec else shrinkSpec },
                    )
                },
                contentAlignment = Alignment.TopCenter,
            ) { s ->
                when {
                    s == "quick" -> QuickAppsPanel(dims)
                    s == "idle" || focus == null -> Box(Modifier.width(dims.idleWidth).height(dims.height))
                    s.startsWith("x:") -> Box(Modifier.padding(top = if (notch) 8.dp else 0.dp)) {
                        Expanded(focus, dims, fg, interactive, onFocusable)
                    }
                    else -> Compact(focus, dims, fg, ui)
                }
            }
        }

        // keep the last bubble item while it fades out
        var lastSecond by remember { mutableStateOf(second) }
        if (second != null) lastSecond = second
        AnimatedVisibility(
            showSecond,
            enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.6f),
            exit = fadeOut(tween(90)),
        ) {
            val b = lastSecond ?: return@AnimatedVisibility
            Row {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.size(dims.height).clip(CircleShape).background(bg)
                        .then(if (interactive) Modifier.clickable { IslandController.expand(b.id) } else Modifier),
                    contentAlignment = Alignment.Center,
                ) { Leading(b, dims.height - 8.dp) }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f,
)

/** Darken an accent enough for white text to stay readable. */
private fun lerpDark(c: Color): Color = if (c.luminance() > 0.35f) lerpColor(c, Color.Black, 0.45f) else c

private fun Modifier.islandGestures(focus: IslandItem?, expanded: Boolean, quick: Boolean): Modifier =
    this
        .pointerInput(focus, expanded, quick) {
            detectTapGestures(
                onTap = {
                    when {
                        quick -> IslandController.collapse()
                        expanded && focus != null -> IslandController.open(focus)
                        focus == null && Prefs[K.quickApps] -> IslandController.toggleQuickApps()
                        else -> IslandController.perform(TapAction.entries[Prefs[K.tapAction]], focus)
                    }
                },
                onLongPress = {
                    when {
                        expanded && focus != null -> when (Prefs[K.expandedLongPress]) {
                            1 -> IslandController.clear(focus)
                            2 -> IslandController.copyCode(focus)
                        }
                        focus == null && Prefs[K.quickApps] -> {
                            // Quick Access mode: long press hides the island and takes a screenshot
                            IslandController.collapse()
                            IslandAccessibilityService.instance?.takeScreenshot()
                        }
                        else -> IslandController.perform(TapAction.entries[Prefs[K.longPressAction]], focus)
                    }
                },
            )
        }
        .pointerInput(focus, expanded) {
            var dx = 0f
            var dy = 0f
            detectDragGestures(
                onDragStart = { dx = 0f; dy = 0f },
                onDrag = { c, d -> c.consume(); dx += d.x; dy += d.y },
                onDragEnd = {
                    val t = 48.dp.toPx()
                    val f = focus ?: return@detectDragGestures
                    if (expanded) {
                        when {
                            dy < -t && abs(dy) > abs(dx) -> IslandController.collapse()
                            abs(dx) > t -> when (if (dx < 0) Prefs[K.swipeLeft] else Prefs[K.swipeRight]) {
                                1 -> IslandController.clear(f)
                                2 -> IslandController.next()
                            }
                        }
                    } else {
                        when {
                            dy > t -> IslandController.expand(f.id)
                            abs(dx) > t && Prefs[K.swipeCompactDismiss] -> IslandController.hide(f)
                            abs(dx) > t -> IslandController.next()
                        }
                    }
                },
            )
        }

// ------------------------------------------------------------------------------------- compact

private val tabular = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

@Composable
private fun Compact(item: IslandItem, dims: IslandDims, fg: Color, ui: IslandUi) {
    val iconSize = dims.height - 10.dp
    val now = rememberNow(item is LiveItem || item is CallItem)
    val trailing: @Composable () -> Unit = {
        when (item) {
            is NotifItem -> {
                val count = ui.items.count { it is NotifItem }
                if (Prefs[K.showAll] && count > 1) Text("$count", color = item.accentColor(), style = tabular)
                else if (item.avatar != null && item.appIcon != null) BitmapImage(item.appIcon, iconSize * 0.62f)
                else Box(Modifier.size(8.dp).clip(CircleShape).background(item.accentColor()))
            }
            is MediaItem -> if (Prefs[K.visualizer]) Bars(item.accentColor(), item.playing, Modifier.width(iconSize * 0.95f).height(iconSize * 0.6f))
                else Icon(if (item.playing) Glyphs.Pause else Glyphs.Play, null, tint = fg, modifier = Modifier.size(iconSize * 0.6f))
            is CallItem -> Text(
                if (item.state == CallState.ACTIVE && item.connectedAt != null) formatClock(now - item.connectedAt) else if (item.state == CallState.RINGING) "Call" else "…",
                color = IOSGreen, style = tabular,
            )
            is LiveItem -> Text(item.clockText(now), color = item.accentColor(), style = tabular, maxLines = 1)
            is EventItem -> Text(item.title, color = item.accentColor(), style = tabular, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Row(
        // Text items (event label, timer, call duration) need a wider island than icon-only items
        Modifier.height(dims.height)
            .width(dims.cutGap + (if (item is EventItem || item is LiveItem || item is CallItem) dims.sideWidth * 1.45f else dims.sideWidth) * 2)
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dims.leftAligned) {
            Spacer(Modifier.width(dims.cutGap))
            Leading(item, iconSize)
            Spacer(Modifier.weight(1f))
            trailing()
            Spacer(Modifier.width(4.dp))
        } else {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { Leading(item, iconSize) }
            Spacer(Modifier.width(dims.cutGap))
            Box(Modifier.weight(1f).padding(end = 4.dp), contentAlignment = Alignment.CenterEnd) { trailing() }
        }
    }
}

// ------------------------------------------------------------------------------------ expanded

@Composable
private fun Expanded(item: IslandItem, dims: IslandDims, fg: Color, interactive: Boolean, onFocusable: (Boolean) -> Unit) {
    Column(Modifier.width(dims.expandedWidth).animateContentSize(spring(dampingRatio = 0.9f, stiffness = 420f)).padding(16.dp)) {
        when (item) {
            is NotifItem -> NotifExpanded(item, fg, interactive, onFocusable)
            is MediaItem -> MediaExpanded(item, fg)
            is CallItem -> CallExpanded(item, fg)
            is LiveItem -> LiveExpanded(item, fg)
            is EventItem -> EventExpanded(item, fg)
        }
    }
}

@Composable
private fun ActionChip(label: String, fg: Color, onClick: () -> Unit) {
    val withBg = Prefs[K.actionBg]
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .then(if (withBg) Modifier.background(fg.copy(alpha = 0.14f)) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

@Composable
private fun NotifExpanded(item: NotifItem, fg: Color, interactive: Boolean, onFocusable: (Boolean) -> Unit) {
    val all by IslandController.ui.collectAsState()
    val others = if (Prefs[K.showAll]) all.items.filterIsInstance<NotifItem>().filter { it.id != item.id }.sortedByDescending { it.postedAt } else emptyList()
    val maxLines = Prefs[K.maxLines].let { if (it == 0) Int.MAX_VALUE else it }

    Row(verticalAlignment = Alignment.Top) {
        Leading(item, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.appLabel, color = fg.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1)
            Text(item.title, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.messages.size > 1) {
                item.messages.forEach { (who, msg) ->
                    Text(if (who.isNotBlank()) "$who: $msg" else msg, color = fg.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            } else if (item.text.isNotBlank()) {
                Text(item.text, color = fg.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    item.image?.let { img ->
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.Image(
            remember(img) { img.asImageBitmap() }, null,
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
    }
    if (item.actions.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item.actions.forEach { a -> ActionChip(a.title, fg) { IslandController.fire(a); IslandController.remove(item.id) } }
        }
    }
    if (item.reply != null && Prefs[K.inlineReply]) {
        var text by remember { mutableStateOf("") }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(fg.copy(alpha = 0.12f)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                if (text.isEmpty()) Text(item.reply.title, color = fg.copy(alpha = 0.45f), fontSize = 14.sp)
                BasicTextField(
                    text, { text = it; IslandController.touch() },
                    enabled = interactive,
                    textStyle = TextStyle(color = fg, fontSize = 14.sp),
                    cursorBrush = SolidColor(IOSBlue),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocusable(true) },
                )
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(if (text.isBlank()) fg.copy(alpha = 0.2f) else IOSBlue)
                    .clickable(enabled = text.isNotBlank()) { IslandController.reply(item, text); onFocusable(false) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Send, "Send", tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
    }
    others.take(4).forEach { o ->
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { IslandController.open(o) }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Leading(o, 28.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(o.title, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(o.text, color = fg.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MediaExpanded(item: MediaItem, fg: Color) {
    val now = rememberNow(item.playing, 250)
    val pos = item.livePosition(now)
    val accent = item.accentColor()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Leading(item, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.artist, color = fg.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (Prefs[K.visualizer]) Bars(accent, item.playing, Modifier.width(30.dp).height(22.dp))
    }
    if (item.duration > 0) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatClock(pos), color = fg.copy(alpha = 0.6f), style = tabular.copy(fontSize = 11.sp))
            com.islet.app.ui.components.OneSlider(
                value = (pos.toFloat() / item.duration).coerceIn(0f, 1f),
                onChange = { IslandController.touch(); item.controller?.transportControls?.seekTo((it * item.duration).toLong()) },
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                active = fg, inactive = fg.copy(alpha = 0.25f), thumb = 0.dp, track = 6.dp,
            )
            Text("-" + formatClock(item.duration - pos), color = fg.copy(alpha = 0.6f), style = tabular.copy(fontSize = 11.sp))
        }
    }
    Spacer(Modifier.height(8.dp))
    val tc = item.controller?.transportControls
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        if (Prefs[K.mediaAppActions] && item.customActions.isNotEmpty()) item.customActions.take(1).forEach { a -> MediaActionButton(a, fg) }
        MediaButton(Glyphs.Prev, fg, 30.dp, "Previous") { tc?.skipToPrevious(); IslandController.touch() }
        MediaButton(if (item.playing) Glyphs.Pause else Glyphs.Play, fg, 40.dp, if (item.playing) "Pause" else "Play") {
            if (item.playing) tc?.pause() else tc?.play(); IslandController.touch()
        }
        MediaButton(Glyphs.Next, fg, 30.dp, "Next") { tc?.skipToNext(); IslandController.touch() }
        if (Prefs[K.mediaAppActions] && item.customActions.size > 1) item.customActions.drop(1).take(1).forEach { a -> MediaActionButton(a, fg) }
        if (!Prefs[K.mediaAppActions]) Box(Modifier.size(26.dp).clip(CircleShape).clickable { IslandController.clear(item) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Delete, "Stop", tint = fg.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun MediaButton(icon: androidx.compose.ui.graphics.vector.ImageVector, fg: Color, size: Dp, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(size + 12.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = fg, modifier = Modifier.size(size))
    }
}

/** A playing app's own button (like, shuffle…) drawn with that app's icon, tinted to match the card. */
@Composable
private fun MediaActionButton(action: ItemAction, fg: Color) {
    val bmp = action.iconBitmap
    if (bmp == null) {
        MediaButton(Glyphs.Apps, fg, 26.dp, action.title) { IslandController.fire(action) }
        return
    }
    val painter = remember(bmp) { androidx.compose.ui.graphics.painter.BitmapPainter(bmp.asImageBitmap()) }
    Box(Modifier.size(38.dp).clip(CircleShape).clickable { IslandController.fire(action) }, contentAlignment = Alignment.Center) {
        Icon(painter, action.title, tint = fg, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun CallExpanded(item: CallItem, fg: Color) {
    val now = rememberNow(item.state == CallState.ACTIVE)
    var keypad by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Leading(item, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when (item.state) { CallState.RINGING -> "Incoming call"; CallState.DIALING -> "Calling…"; CallState.HOLDING -> "On hold"; else -> item.connectedAt?.let { formatClock(now - it) } ?: "Connected" },
                color = fg.copy(alpha = 0.6f), style = tabular.copy(fontWeight = FontWeight.Normal),
            )
            Text(item.name, color = fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (item.state == CallState.RINGING) {
            item.decline?.let { RoundButton(Glyphs.CallEnd, IOSRed, size = 46.dp) { IslandController.fire(it) } }
            Spacer(Modifier.width(12.dp))
            item.answer?.let { RoundButton(Glyphs.Phone, IOSGreen, size = 46.dp) { IslandController.fire(it) } }
        }
    }
    if (item.state != CallState.RINGING) {
        Spacer(Modifier.height(14.dp))
        if (keypad && item.keypad != null) {
            val keys = listOf("123", "456", "789", "*0#")
            keys.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { c ->
                        Box(Modifier.size(44.dp).clip(CircleShape).background(fg.copy(alpha = 0.12f)).clickable { item.keypad.invoke(c); IslandController.touch() }, contentAlignment = Alignment.Center) {
                            Text("$c", color = fg, fontSize = 18.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            item.toggleMute?.let { RoundButton(if (item.muted) Glyphs.MicOff else Glyphs.Mic, if (item.muted) fg else fg.copy(alpha = 0.16f), if (item.muted) Color.Black else fg, 46.dp) { it(); IslandController.touch() } }
            item.keypad?.let { RoundButton(Glyphs.Dialpad, if (keypad) fg else fg.copy(alpha = 0.16f), if (keypad) Color.Black else fg, 46.dp) { keypad = !keypad; IslandController.touch() } }
            item.toggleSpeaker?.let { RoundButton(Glyphs.Speaker, if (item.speaker) fg else fg.copy(alpha = 0.16f), if (item.speaker) Color.Black else fg, 46.dp) { it(); IslandController.touch() } }
            item.decline?.let { RoundButton(Glyphs.CallEnd, IOSRed, size = 46.dp) { IslandController.fire(it) } }
        }
    }
}

@Composable
private fun LiveExpanded(item: LiveItem, fg: Color) {
    val now = rememberNow(item.base != null)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Leading(item, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.text.isNotBlank()) Text(item.text, color = fg.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (item.base != null) Text(item.clockText(now), color = item.accentColor(), style = tabular.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
    }
    if (item.actions.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { item.actions.forEach { a -> ActionChip(a.title, fg) { IslandController.fire(a) } } }
    }
}

@Composable
private fun EventExpanded(item: EventItem, fg: Color) {
    val accent = item.accentColor()
    Row(verticalAlignment = Alignment.CenterVertically) {
        GlyphCircle(eventGlyph(item), accent, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.subtitle, color = fg.copy(alpha = 0.6f), fontSize = 13.sp)
            Text(item.title, color = fg, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    item.level?.let { lvl ->
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(fg.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth(lvl / 100f).height(8.dp).clip(RoundedCornerShape(50)).background(accent))
        }
    }
}

// --------------------------------------------------------------------------------- quick apps

@Composable
private fun QuickAppsPanel(dims: IslandDims) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val v by Prefs.version.collectAsState()
    val apps = remember(v) {
        Prefs.list(K.quickAppsList).take(6).map { QuickApp(it, Images.appLabel(ctx, it), Images.appIcon(ctx, it)) }
    }
    Row(
        Modifier.width(dims.expandedWidth).padding(14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (apps.isEmpty()) Text("Pick apps in Behavior → Quick Access Apps", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        apps.forEach { a ->
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).clickable { IslandController.launchPackage(a.pkg); IslandController.collapse() }) {
                BitmapImage(a.icon, 46.dp, RoundedCornerShape(12.dp))
            }
        }
    }
}

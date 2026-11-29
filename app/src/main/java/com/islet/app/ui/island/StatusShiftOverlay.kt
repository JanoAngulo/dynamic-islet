package com.islet.app.ui.island

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow

/** A captured status bar, split around the island. */
data class StatusShot(
    val left: ImageBitmap,
    val right: ImageBitmap,
    /** One-pixel rows of the status bar background above the icons, matching [left] and [right] in width. */
    val leftBg: ImageBitmap,
    val rightBg: ImageBitmap,
    /** x where the right half starts, in px. */
    val rightStart: Int,
    val screenWidth: Int,
    val height: Int,
    val takenAt: Long,
)

/**
 * "Interactive statusbar": covers the real status bar icons with a screenshot of them and slides the
 * left and right halves out to the sides while the island is active, then back in.
 *
 * Only the icon areas are masked, using the status bar's own background stretched down from a row
 * above the icons, so the bar stays see-through instead of turning into a solid block.
 */
@Composable
fun StatusShiftOverlay(shot: StateFlow<StatusShot?>, shifted: StateFlow<Boolean>) {
    val s by shot.collectAsState()
    val on by shifted.collectAsState()
    // No bounce, ~400 ms: icons ease a short distance outward while fading, then ease back in
    val p by animateFloatAsState(
        if (on) 1f else 0f, spring(dampingRatio = 1f, stiffness = 300f), label = "shift",
    )
    val shotNow = s ?: return
    if (p == 0f && !on) return
    val density = LocalDensity.current
    val heightDp = with(density) { shotNow.height.toDp() }
    val leftW = with(density) { shotNow.left.width.toDp() }
    val rightW = with(density) { shotNow.right.width.toDp() }
    val shift = with(density) { 28.dp.toPx() }
    Box(Modifier.fillMaxWidth().height(heightDp)) {
        Image(shotNow.leftBg, null, Modifier.size(leftW, heightDp), contentScale = ContentScale.FillBounds)
        Image(
            shotNow.rightBg, null,
            Modifier.offset { IntOffset(shotNow.rightStart, 0) }.size(rightW, heightDp),
            contentScale = ContentScale.FillBounds,
        )
        Image(
            shotNow.left, null,
            Modifier.offset { IntOffset((-p * shift).toInt(), 0) }.alpha(1f - p),
        )
        Image(
            shotNow.right, null,
            Modifier.offset { IntOffset(shotNow.rightStart + (p * shift).toInt(), 0) }.alpha(1f - p),
        )
    }
}

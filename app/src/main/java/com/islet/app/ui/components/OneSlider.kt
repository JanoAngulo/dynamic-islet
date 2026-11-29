package com.islet.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One UI-style slider. [value] is 0..1. Tap or drag anywhere on the track.
 * thumb = 0.dp gives a media-style progress bar without a knob.
 */
@Composable
fun OneSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    active: Color,
    inactive: Color,
    thumb: Dp = 22.dp,
    track: Dp = 6.dp,
    enabled: Boolean = true,
    onChangeFinished: () -> Unit = {},
) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onChangeFinished)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(maxOf(thumb, 24.dp))
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                if (enabled) setProgress { change(it.coerceIn(0f, 1f)); done(); true }
            }
            .then(
                if (!enabled) Modifier else Modifier
                    .pointerInput(Unit) {
                        detectTapGestures { change((it.x / size.width).coerceIn(0f, 1f)); done() }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { done() },
                        ) { c, _ -> c.consume(); change((c.position.x / size.width).coerceIn(0f, 1f)) }
                    },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val v = value.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(track).clip(RoundedCornerShape(50)).background(inactive)) {
            Box(Modifier.fillMaxWidth(v).fillMaxHeight().background(if (enabled) active else active.copy(alpha = 0.4f)))
        }
        if (thumb > 0.dp) {
            Box(
                Modifier.offset(x = (maxWidth - thumb) * v).size(thumb).shadow(2.dp, CircleShape).clip(CircleShape)
                    .background(if (enabled) active else active.copy(alpha = 0.4f)),
            )
        }
    }
}

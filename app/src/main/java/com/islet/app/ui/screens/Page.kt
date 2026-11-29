package com.islet.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.ui.theme.OneUi

/**
 * One UI page: a tall header with a large title (easy to reach content sits lower on the screen),
 * collapsing into a compact toolbar with the title as you scroll.
 */
@Composable
fun Page(
    title: String,
    @Suppress("UNUSED_PARAMETER") backLabel: String? = null,
    onBack: (() -> Unit)? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = OneUi.colors
    val scrollState = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val headerHeight = (maxHeight * 0.14f).coerceIn(112.dp, 136.dp)
        val toolbar = 56.dp
        val density = LocalDensity.current
        val collapse by remember(headerHeight) {
            derivedStateOf {
                val range = with(density) { (headerHeight - toolbar).toPx() }
                (scrollState.value / range).coerceIn(0f, 1f)
            }
        }

        Column(Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(scrollState) else Modifier)) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Box(Modifier.fillMaxWidth().height(headerHeight), contentAlignment = Alignment.BottomStart) {
                Text(
                    title, color = c.label, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, lineHeight = 38.sp,
                    modifier = Modifier.padding(start = 28.dp, end = 28.dp, bottom = 20.dp).alpha(1f - collapse).semantics { heading() },
                )
            }
            content()
            Spacer(Modifier.height(32.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }

        // Compact toolbar: back arrow always; small title fades in once the large title scrolls away
        Column(Modifier.fillMaxWidth().background(c.background.copy(alpha = collapse))) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Row(Modifier.fillMaxWidth().height(toolbar).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.ArrowBack, "Navigate up", tint = c.label) }
                } else Spacer(Modifier.width(16.dp))
                Text(
                    title, color = c.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp).alpha(((collapse - 0.6f) / 0.4f).coerceIn(0f, 1f)),
                )
            }
        }
    }
}

@Composable
fun Hint(text: String) {
    Box(Modifier.padding(horizontal = 36.dp, vertical = 8.dp)) {
        Text(text, color = OneUi.colors.secondary, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

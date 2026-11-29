package com.islet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Samsung One UI–style palette (light / dark). */
@Immutable
data class OneUiColors(
    val background: Color,
    val card: Color,
    val label: Color,
    val secondary: Color,
    val tertiary: Color,
    val separator: Color,
    /** One UI blue: switches, sliders, selected values, links. */
    val tint: Color,
    val green: Color,
    val red: Color,
    /** Off-state track and input fills. */
    val fill: Color,
    val dark: Boolean,
)

private val Light = OneUiColors(
    background = Color(0xFFF6F6F6), card = Color.White, label = Color(0xFF1A1A1A),
    secondary = Color(0xFF7C7C7C), tertiary = Color(0xFFB4B4B4), separator = Color(0xFFE6E6E6),
    tint = Color(0xFF0381FE), green = Color(0xFF1DB954), red = Color(0xFFE5393B), fill = Color(0xFFDADADA), dark = false,
)
private val Dark = OneUiColors(
    background = Color(0xFF010101), card = Color(0xFF171717), label = Color(0xFFF5F5F5),
    secondary = Color(0xFF9C9C9C), tertiary = Color(0xFF5E5E5E), separator = Color(0xFF2A2A2A),
    tint = Color(0xFF3E91FF), green = Color(0xFF3DDC84), red = Color(0xFFFF5B5B), fill = Color(0xFF3C3C3C), dark = true,
)

val LocalOneUi = staticCompositionLocalOf { Light }

object OneUi {
    val colors: OneUiColors @Composable get() = LocalOneUi.current
}

@Composable
fun IsletTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) Dark else Light
    val scheme = if (c.dark) darkColorScheme(primary = c.tint, background = c.background, surface = c.card)
    else lightColorScheme(primary = c.tint, background = c.background, surface = c.card)
    CompositionLocalProvider(LocalOneUi provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

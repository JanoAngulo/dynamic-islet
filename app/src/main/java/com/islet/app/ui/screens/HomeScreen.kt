package com.islet.app.ui.screens

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.islet.app.data.Event
import com.islet.app.data.K
import com.islet.app.data.Perms
import com.islet.app.data.collect
import com.islet.app.island.Demo
import com.islet.app.island.IslandController
import com.islet.app.service.Geometry
import com.islet.app.ui.components.Divider
import com.islet.app.ui.components.Glyphs
import com.islet.app.ui.components.NavRow
import com.islet.app.ui.components.PrefSwitch
import com.islet.app.ui.components.Section
import com.islet.app.ui.island.IslandSurface
import com.islet.app.ui.island.rememberDims
import com.islet.app.ui.theme.OneUi

/** Increments every time the host activity resumes; use as a key to re-check permissions. */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
fun HomeScreen(go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val ready = remember(tick) { Perms.notificationAccess(ctx) && Perms.accessibility(ctx) }
    val enabled by K.enabled.collect()

    Page("Dynamic Islet") {
        PreviewCard()

        if (!ready) Section(footer = "Dynamic Islet needs notification access and its accessibility service to draw the island.") {
            NavRow("Finish setup", "Permissions are missing", Icons.Default.Warning, Color(0xFFFF9500)) { go(Route.Onboarding) }
        }

        Section {
            PrefSwitch(K.enabled, "Show island", if (enabled) "Active" else "Paused", Glyphs.Island, Color.Black)
        }

        Section("Setup") {
            NavRow("Notifications", "Apps, events and filters", Icons.Default.Notifications, Color(0xFFFF3B30)) { go(Route.Notifications) }
            Divider()
            NavRow("Behavior", "Display settings and interaction", Glyphs.Gesture, Color(0xFF007AFF)) { go(Route.Behavior) }
            Divider()
            NavRow("Appearance", "Colours, icons, animations", Glyphs.Palette, Color(0xFFAF52DE)) { go(Route.Appearance) }
            Divider()
            NavRow("Position & size", "Fit the island to your camera", Glyphs.Tune, Color(0xFF8E8E93)) { go(Route.Position) }
            Divider()
            NavRow("Lockscreen Apps", "Live activities on the lockscreen", Glyphs.Timer, Color(0xFFFF9500)) { go(Route.Lockscreen) }
            Divider()
            NavRow("Calls", "Call island and dialer", Glyphs.Phone, Color(0xFF34C759)) { go(Route.Calls) }
        }

        Section("Try it", "Sends sample content to the island. Samples end on their own after about a minute; you can also stop them from the card (trash, hang up) or with Stop all samples.") {
            NavRow("Stop all samples", null, Icons.Default.Close, Color(0xFFFF3B30)) { Demo.clearAll() }
            Divider()
            NavRow("Notification", null, Icons.Default.Notifications, Color(0xFF34C759)) { Demo.notification() }
            Divider()
            NavRow("Music", null, Glyphs.Play, Color(0xFFFF2D55)) { Demo.music() }
            Divider()
            NavRow("Incoming call", null, Glyphs.Phone, Color(0xFF34C759)) { Demo.call() }
            Divider()
            NavRow("Timer", null, Glyphs.Timer, Color(0xFFFF9500)) { Demo.timer() }
            Divider()
            NavRow("Stopwatch", null, Glyphs.Timer, Color(0xFFFF9500)) { Demo.stopwatch() }
            Divider()
            NavRow("Voice recording", null, Glyphs.Mic, Color(0xFFFF3B30)) { Demo.recorder() }
            Divider()
            NavRow("Navigation", null, Glyphs.Navigation, Color(0xFF007AFF)) { Demo.navigation() }
            Divider()
            NavRow("Charging", null, Glyphs.Bolt, Color(0xFF34C759)) { Demo.event(Event.CHARGING) }
            Divider()
            NavRow("Low battery", null, Glyphs.Battery, Color(0xFFFF3B30)) { Demo.event(Event.LOW) }
            Divider()
            NavRow("Bluetooth", null, Glyphs.Bluetooth, Color(0xFF007AFF)) { Demo.event(Event.BLUETOOTH) }
            Divider()
            NavRow("Silent mode", null, Glyphs.Silent, Color(0xFFFF9500)) { Demo.event(Event.RINGER) }
        }

        Section {
            NavRow("Help & backup", null, Glyphs.Help, Color(0xFF5856D6)) { go(Route.Help) }
        }
    }
}

/** Mock status bar with the island rendered from the current settings and content. */
@Composable
private fun PreviewCard() {
    val ui by IslandController.ui.collectAsState()
    IslandController.env.collectAsState().value
    val density = LocalDensity.current
    Column(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF4A5A86), Color(0xFF8A6FA8), Color(0xFFE29A84)))),
        ) {
            val w = with(density) { maxWidth.roundToPx() }
            val hole = with(density) { 26.dp.roundToPx() }
            val geo = remember(w) { Geometry(w, w * 2, Rect(w / 2 - hole / 2, 0, w / 2 + hole / 2, hole + with(density) { 10.dp.roundToPx() }), with(density) { 30.dp.roundToPx() }) }
            val previewUi = ui.copy(expanded = false, quickAppsOpen = false)
            val focus = IslandController.focused(previewUi)
            val dims = rememberDims(geo, false)
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.TopCenter) {
                IslandSurface(previewUi, focus, IslandController.secondary(previewUi), dims, interactive = false)
            }
            Text(
                if (focus == null) "Island preview · try a sample below" else "Live preview",
                color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
        Text(
            "The preview follows your Appearance and Position settings.",
            color = OneUi.colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 6.dp),
        )
    }
}

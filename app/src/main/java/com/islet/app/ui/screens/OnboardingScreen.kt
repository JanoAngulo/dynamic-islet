package com.islet.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.data.K
import com.islet.app.data.Perms
import com.islet.app.data.Prefs
import com.islet.app.ui.components.Glyphs
import com.islet.app.ui.theme.OneUi

private data class Step(
    val icon: ImageVector,
    val color: Color,
    val title: String,
    val body: String,
    val action: String?,
    val done: (android.content.Context) -> Boolean = { false },
    val run: (android.content.Context) -> Unit = {},
)

@Composable
fun OnboardingScreen(onSelectApps: () -> Unit, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val steps = remember {
        listOf(
            Step(Glyphs.Island, Color.Black, "Dynamic Island for Android",
                "Notifications, music, calls, timers and system events live in a small island around your camera. Tap to expand, swipe to act.", null),
            Step(Glyphs.Shield, Color(0xFF34C759), "Your data stays here",
                "Dynamic Islet works offline. It has no account and no analytics, and it never sends your notifications anywhere.", null),
            Step(Icons.Default.Notifications, Color(0xFFFF3B30), "Notification access",
                "Lets Dynamic Islet see arriving notifications and music so it can show them in the island.\n\nGreyed out? Tap \"App info\" below, then ⋮ → Allow restricted settings.", "Allow access",
                done = { Perms.notificationAccess(it) }, run = { Perms.openNotificationAccess(it) }),
            Step(Glyphs.Island, Color(0xFF007AFF), "Draw the island",
                "Turn on Dynamic Islet under Accessibility → Installed apps. The Accessibility API is used only to draw the island above other apps, detect the app in the foreground, and take screenshots when you ask. No data is collected or shared.\n\nGreyed out? Tap \"App info\" below, then ⋮ → Allow restricted settings.",
                "Open Accessibility", done = { Perms.accessibility(it) }, run = { Perms.openAccessibility(it) }),
            Step(Glyphs.Bolt, Color(0xFFFF9500), "Keep running",
                "Some phones stop background apps. Allow Dynamic Islet to run without battery restrictions so the island doesn't disappear.",
                "Allow", done = { Perms.batteryUnrestricted(it) }, run = { Perms.requestBattery(it) }),
            Step(Glyphs.Apps, Color(0xFF5856D6), "Choose apps",
                "Pick which apps can show notifications in the island. Music, calls and timers always work.", "Select apps",
                done = { Prefs.list(K.allowedApps).isNotEmpty() }, run = { onSelectApps() }),
            Step(Icons.Default.CheckCircle, Color(0xFF34C759), "You're all set",
                "Try the samples on the home screen to see each island state.", null),
        )
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index]
    val done = remember(tick, index) { step.done(ctx) }
    val c = OneUi.colors

    Column(
        Modifier.fillMaxSize().background(c.background).windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // progress dots
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.indices.forEach { i ->
                Box(Modifier.height(6.dp).width(if (i == index) 20.dp else 6.dp).clip(CircleShape).background(if (i <= index) c.label else c.fill))
            }
        }
        AnimatedContent(
            index, Modifier.weight(1f),
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
            label = "step",
        ) { i ->
            val s = steps[i]
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(32.dp)).background(s.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(s.icon, null, tint = if (s.color == Color.Black) c.label else s.color, modifier = Modifier.size(50.dp))
                }
                Spacer(Modifier.height(28.dp))
                Text(s.title, color = c.label, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(12.dp))
                Text(s.body, color = c.secondary, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
            }
        }

        val primaryLabel = when {
            step.action != null && !done -> step.action
            index == steps.lastIndex -> "Get started"
            else -> "Continue"
        }
        if (step.action != null && done) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                Icon(Icons.Default.CheckCircle, null, tint = c.green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Done", color = c.green, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(50)).background(c.tint)
                .clickable {
                    when {
                        step.action != null && !done -> step.run(ctx)
                        index == steps.lastIndex -> { Prefs[K.onboarded] = true; onFinish() }
                        else -> index++
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Text(primaryLabel, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        // Sideloaded apps: Android 13+ blocks these two special accesses until "restricted settings" are allowed
        if (!done && (index == 2 || index == 3)) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { Perms.openAppInfo(ctx) },
                contentAlignment = Alignment.Center,
            ) { Text("App info", color = c.tint, fontSize = 17.sp) }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                if (index < steps.lastIndex) index++ else { Prefs[K.onboarded] = true; onFinish() }
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (step.action != null && !done) "Not now" else if (index > 0) "Skip" else "", color = c.tint, fontSize = 17.sp)
        }
    }
}

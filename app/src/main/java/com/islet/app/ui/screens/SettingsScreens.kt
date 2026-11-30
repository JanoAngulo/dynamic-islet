package com.islet.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.islet.app.data.Event
import com.islet.app.data.K
import com.islet.app.data.Perms
import com.islet.app.data.Prefs
import com.islet.app.data.TapAction
import com.islet.app.data.Timeouts
import com.islet.app.data.collect
import com.islet.app.island.IslandController
import com.islet.app.ui.components.ButtonRow
import com.islet.app.ui.components.ColorRow
import com.islet.app.ui.components.Divider
import com.islet.app.ui.components.Glyphs
import com.islet.app.ui.components.NavRow
import com.islet.app.ui.components.PrefChoice
import com.islet.app.ui.components.PrefSlider
import com.islet.app.ui.components.PrefSwitch
import com.islet.app.ui.components.RadioGroup
import com.islet.app.ui.components.Section
import com.islet.app.ui.components.SwitchRow
import com.islet.app.ui.theme.OneUi

private fun hm(min: Int) = "%02d:%02d".format(min / 60, min % 60)

// ----------------------------------------------------------------------------- Notifications

@Composable
fun NotificationsScreen(back: () -> Unit, go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val showAll by K.showAll.collect()
    val sleep by K.sleepEnabled.collect()
    val apps = Prefs.list(K.allowedApps).size
    Page("Notifications", "Dynamic Islet", back) {
        Section {
            NavRow("Apps", "Choose which apps can show the island", Glyphs.Apps, Color(0xFF5856D6), value = "$apps") { go(Route.Apps) }
            Divider()
            NavRow("System events", "Battery, Bluetooth, connection, sound mode", Glyphs.Bolt, Color(0xFF34C759)) { go(Route.Events) }
        }
        Section("Notification count") {
            RadioGroup(listOf("Show latest notification", "Show all notifications"), if (showAll) 1 else 0) { Prefs[K.showAll] = it == 1 }
        }
        Section("Ignore notifications", "Music, calls and timers always show.") {
            PrefSwitch(K.ignoreScreenOff, "Screen off", "Ignore while the screen is off")
            Divider(false)
            PrefSwitch(K.ignoreOngoing, "Non-removable", "Ignore persistent notifications")
            Divider(false)
            PrefSwitch(K.ignoreDnd, "Do Not Disturb", "Ignore while Do Not Disturb is on")
            Divider(false)
            PrefSwitch(K.ignoreSensitive, "Sensitive content", "Ignore one-time passwords and codes")
            Divider(false)
            PrefSwitch(K.ignoreUnlocked, "Phone unlocked", "Only show while the phone is locked")
        }
        Section("Sleep schedule", "No new notifications or events reach the island during these hours.") {
            PrefSwitch(K.sleepEnabled, "Scheduled quiet hours", icon = Glyphs.Moon, iconColor = Color(0xFF5856D6))
            if (sleep) {
                Divider(false)
                PrefSlider(K.sleepStart, "From", step = 15, label = ::hm)
                Divider(false)
                PrefSlider(K.sleepEnd, "Until", step = 15, label = ::hm)
            }
        }
        val tick = rememberResumeTick()
        val secure = remember(tick) { Perms.secureSettings(ctx) }
        val blockHeadsUp by K.blockHeadsUp.collect()
        Section(
            "System pop-ups",
            if (secure) "Turns off Android's own heads-up banners so notifications only show in the island. Turning this off restores them."
            else "Prevents double popups. One-time setup: connect your phone with USB debugging and run the command below, then come back.",
        ) {
            SwitchRow("Turn off system pop-ups", blockHeadsUp && secure, { on ->
                if (Perms.setSystemHeadsUp(ctx, !on)) Prefs[K.blockHeadsUp] = on
                else Toast.makeText(ctx, "Permission missing", Toast.LENGTH_SHORT).show()
            }, enabled = secure)
            if (!secure) {
                Divider(false)
                ButtonRow("Copy ADB command") { copy(ctx, Perms.grantSecureCommand(ctx)) }
            }
        }
        Section("Extras", "Or turn off \"Pop on screen\" per app in system notification settings. On Android 15, sensitive content is hidden from other apps until you allow it with: adb shell appops set ${ctx.packageName} RECEIVE_SENSITIVE_NOTIFICATIONS allow") {
            NavRow("System notification settings") { Perms.openNotificationSettings(ctx) }
            Divider(false)
            ButtonRow("Copy ADB command") {
                copy(ctx, "adb shell appops set ${ctx.packageName} RECEIVE_SENSITIVE_NOTIFICATIONS allow")
            }
        }
    }
}

private fun copy(ctx: android.content.Context, text: String) {
    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Dynamic Islet", text))
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

@Composable
fun EventsScreen(back: () -> Unit) {
    val v by Prefs.version.collectAsState()
    Page("System events", "Notifications", back) {
        Section("Show in island") {
            Event.entries.forEachIndexed { i, e ->
                if (i > 0) Divider(false)
                SwitchRow(e.label, remember(v) { e.name in Prefs.list(K.allowedEvents) }, { Prefs.toggleIn(K.allowedEvents, e.name, it) })
            }
        }
        Section("Event colours") {
            Event.entries.forEachIndexed { i, e ->
                if (i > 0) Divider(false)
                ColorRow(e.label, remember(v) { Prefs.eventColor(e) }, { Prefs.setEventColor(e, it) })
            }
        }
    }
}

// ------------------------------------------------------------------------------------ Behavior

@Composable
fun BehaviorScreen(back: () -> Unit, go: (Route) -> Unit) {
    val showAlways by K.showAlways.collect()
    val quick by K.quickApps.collect()
    val actions = TapAction.entries.map { it.label }
    Page("Behavior", "Dynamic Islet", back) {
        Section("Popup") {
            PrefSwitch(K.twoPopups, "Allow two popups", "Show a second bubble when several items are active")
        }
        Section("Display", "Auto expand can be set per app under Notifications → Apps.") {
            PrefSwitch(K.hideInForeground, "Hide in foreground", "Hide when the same app is open")
            Divider(false)
            PrefChoice(K.landscapeMode, "In landscape", listOf("Hidden", "At the camera", "Top centre"))
            Divider(false)
            PrefSwitch(K.showAlways, "Show always", "Keep a small island to simulate a camera cutout")
            Divider(false)
            PrefSwitch(K.quickApps, "Quick Access Apps", "Tap the idle island to open up to 6 favourite apps; long press for a screenshot", enabled = showAlways)
            if (quick && showAlways) {
                Divider(false)
                NavRow("Choose apps", value = "${Prefs.list(K.quickAppsList).size}/6") { go(Route.QuickApps) }
            }
            Divider(false)
            PrefSwitch(K.showOnLockscreen, "Show on lockscreen")
            Divider(false)
            PrefSwitch(K.hideWithShade, "Hide with notification shade", "Hide while the notification panel is open")
        }
        val ctx = LocalContext.current
        val tick = rememberResumeTick()
        val secure = remember(tick) { Perms.secureSettings(ctx) }
        val usage = remember(tick) { Perms.usageAccess(ctx) }
        val pausing by K.pauseEnabled.collect()
        Section(
            "Protected apps",
            "Banking apps often refuse to open while an accessibility service is on. The island switches itself off for the apps you pick here, then comes back when you leave them." +
                if (secure) "" else "\n\nTo let it switch itself back on, connect your phone with USB debugging and run the command below.",
        ) {
            PrefSwitch(K.pauseEnabled, "Pause for protected apps")
            if (pausing) {
                Divider(false)
                NavRow("Choose apps", value = "${Prefs.list(K.pauseApps).size}") { go(Route.PauseApps) }
                if (!secure) {
                    Divider(false)
                    ButtonRow("Copy ADB command") { copy(ctx, Perms.grantSecureCommand(ctx)) }
                }
                if (secure && !usage) {
                    Divider(false)
                    NavRow("Allow usage access", value = "Off") { Perms.openUsageAccess(ctx) }
                }
            }
        }
        Section("Auto hide") {
            PrefSlider(K.compactTimeout, "Small island after", label = Timeouts::label)
            Divider(false)
            PrefSlider(K.expandedTimeout, "Expanded island after", label = Timeouts::label)
            Divider(false)
            PrefSwitch(K.collapseOutside, "Collapse when touching outside")
        }
        Section("Small island") {
            PrefChoice(K.tapAction, "Tap", actions)
            Divider(false)
            PrefChoice(K.longPressAction, "Long press", actions)
            Divider(false)
            PrefSwitch(K.swipeCompactDismiss, "Swipe left / right to dismiss", "Otherwise swiping shows the next item")
        }
        Section("Expanded island", "When expanded, a tap opens the app and swiping up collapses the island.") {
            PrefChoice(K.expandedLongPress, "Long press", listOf("Disabled", "Clear notification", "Copy code, number or email"))
            Divider(false)
            PrefChoice(K.swipeLeft, "Swipe left", listOf("Disabled", "Clear notification", "Next item"))
            Divider(false)
            PrefChoice(K.swipeRight, "Swipe right", listOf("Disabled", "Clear notification", "Next item"))
            Divider(false)
            PrefSwitch(K.inlineReply, "Send replies", "Reply from the island when the app supports it")
        }
    }
}

// ---------------------------------------------------------------------------------- Appearance

@Composable
fun AppearanceScreen(back: () -> Unit, go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val icon by K.iconSource.collect()
    val defColor by K.defaultColor.collect()
    val visualizer by K.visualizer.collect()
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Page("Appearance", "Dynamic Islet", back) {
        Section("Island") {
            PrefSwitch(K.notchStyle, "Show as notch", "Attach the island to the top edge instead of floating")
            Divider(false)
            PrefSwitch(K.actionBg, "Button backgrounds", "Show action buttons on a filled background")
        }
        Section("Animations") {
            PrefSwitch(K.premiumAnim, "Fluid animations", "Springy transitions when items appear and change")
            Divider(false)
            PrefSwitch(K.fastAnim, "Quick animations", "Faster expand and collapse")
            Divider(false)
            PrefSwitch(K.popEffect, "Pop effect", "Bounce when a new item arrives")
            Divider(false)
            PrefChoice(K.glowEffect, "Glow on new notification", listOf("Off", "Background", "Border"))
            Divider(false)
            PrefSwitch(K.interactiveStatusbar, "Interactive statusbar", "Clock and icons slide out to the sides when the island appears, then slide back")
        }
        Section("Messages") {
            PrefSwitch(K.reverseOrder, "Reverse order", "Show the oldest message on top")
            Divider(false)
            PrefSwitch(K.showImages, "Show images", "Show pictures from notifications")
            Divider(false)
            PrefSlider(K.maxLines, "Maximum text lines", label = { if (it == 0) "No limit" else "$it" })
        }
        Section("Colours") {
            ColorRow("Island colour", defColor, { Prefs[K.defaultColor] = it })
            Divider(false)
            PrefChoice(K.autoColor, "Auto colour", listOf("Off", "Grey border", "Border from app icon", "Background from app icon", "Material You background"))
            Divider(false)
            NavRow("App colours", "A custom colour for each app") { go(Route.AppColors) }
            Divider(false)
            NavRow("Event colours") { go(Route.Events) }
        }
        Section("Music", "With microphone permission the bars follow the actual music (the audio output is analysed, nothing is recorded). Without it, the bars animate on their own.") {
            SwitchRow("Visualizer", visualizer, {
                Prefs[K.visualizer] = it; if (it && !Perms.audio(ctx)) mic.launch(Manifest.permission.RECORD_AUDIO)
            }, "Animated bars next to the song")
            Divider(false)
            PrefChoice(K.visualizerColor, "Visualizer colour", listOf("From album cover", "Multicolour", "White"), enabled = visualizer)
            Divider(false)
            PrefSwitch(K.mediaAppActions, "App media buttons", "Use the playing app's own buttons (like, shuffle…)")
        }
        Section("Icons") {
            RadioGroup(listOf("Contact photos and album covers", "App icons", "Small notification icons"), icon) { Prefs[K.iconSource] = it }
        }
    }
}

// ----------------------------------------------------------------------------------- Position

@Composable
fun PositionScreen(back: () -> Unit) {
    // Keep the real island on screen while this page is open, so every slider change is visible on the camera
    LifecycleResumeEffect(Unit) {
        IslandController.setPositionPreview(true)
        onPauseOrDispose { IslandController.setPositionPreview(false) }
    }
    Page("Position & size", "Dynamic Islet", back) {
        Section("Camera cutout", "Dynamic Islet centres the island on your camera automatically. Fine-tune it here; the island at the top of your screen stays visible and updates live.") {
            PrefChoice(K.alignment, "Position", listOf("Centre", "Left"))
        }
        Section("Fine-tune") {
            PrefSlider(K.offsetX, "Horizontal position", label = { "$it px" })
            Divider(false)
            PrefSlider(K.offsetY, "Vertical position", label = { "$it px" })
            Divider(false)
            PrefSlider(K.sizeX, "Width", label = { "$it px" })
            Divider(false)
            PrefSlider(K.sizeY, "Height", label = { "$it px" })
            Divider(false)
            ButtonRow("Reset", OneUi.colors.red) { Prefs.reset(K.offsetX, K.offsetY, K.sizeX, K.sizeY) }
        }
        Section("General") {
            PrefSlider(K.rounding, "Edge rounding", label = { "$it%" })
            Divider(false)
            PrefSlider(K.maxWidth, "Expanded width", step = 10, label = { "$it%" })
        }
    }
}

// --------------------------------------------------------------------------------- Lockscreen

@Composable
fun LockscreenScreen(back: () -> Unit) {
    val on by K.liveLock.collect()
    val auto by K.llAuto.collect()
    Page("Lockscreen Apps", "Dynamic Islet", back) {
        Section(footer = "Shows live activities as a card near the bottom of the lockscreen.") {
            PrefSwitch(K.liveLock, "Lockscreen Apps", icon = Glyphs.Timer, iconColor = Color(0xFFFF9500))
        }
        Section("Activities") {
            PrefSwitch(K.llMusic, "Music", enabled = on)
            Divider(false)
            PrefSwitch(K.llTimer, "Timer and stopwatch", enabled = on)
            Divider(false)
            PrefSwitch(K.llRecorder, "Voice recording", enabled = on)
            Divider(false)
            PrefSwitch(K.llNavi, "Navigation", enabled = on)
        }
        Section("Position and size") {
            PrefSwitch(K.llAuto, "Position automatically", enabled = on)
            Divider(false)
            PrefSlider(K.llBottom, "Distance from bottom", enabled = on && !auto, label = { "$it dp" })
            Divider(false)
            PrefSlider(K.llWidth, "Width", enabled = on && !auto, label = { "$it%" })
            Divider(false)
            PrefSlider(K.llHeight, "Height", enabled = on && !auto, label = { "$it dp" })
        }
        Hint("Tap: expand\nPull up and release: next activity\nSwipe down: hide until the screen turns on again\nExpanded, swipe sideways: remove\nExpanded, tap outside: collapse")
        Hint("On Samsung phones the Now Bar sits in the same place. Turn it off for the apps you show here.")
    }
}

// ---------------------------------------------------------------------------------------- Calls

@Composable
fun CallsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val dialer = remember(tick, refresh) { Perms.isDialer(ctx) }
    val contacts = remember(tick, refresh) { Perms.contacts(ctx) }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    Page("Calls", "Dynamic Islet", back) {
        Section(footer = "Calls from any phone app show in the island with answer and decline buttons. Make Dynamic Islet your default phone app to also get mute, speaker and keypad controls in the island.") {
            SwitchRow("Full call control", dialer, {
                if (it && !dialer) role.launch(Perms.dialerRoleIntent(ctx)) else Perms.openAppSettings(ctx)
            }, "Dynamic Islet as default phone app", Glyphs.Phone, Color(0xFF34C759))
        }
        Section(footer = "Shows names and photos for incoming numbers.") {
            SwitchRow("Contact names and photos", contacts, {
                if (it) perms.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE))
                else Perms.openAppSettings(ctx)
            })
        }
        Section {
            NavRow("Open dialer") {
                ctx.startActivity(android.content.Intent(ctx, DialerActivity::class.java))
            }
        }
    }
}

// ----------------------------------------------------------------------------------------- Help

@Composable
fun HelpScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val bt = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Page("Help & backup", "Dynamic Islet", back) {
        Section("Backup", "Settings are copied as text. Paste them on another phone and tap Restore.") {
            ButtonRow("Copy settings to clipboard") { copy(ctx, Prefs.exportJson()) }
            Divider(false)
            ButtonRow("Restore settings from clipboard") {
                val text = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                Toast.makeText(ctx, if (Prefs.importJson(text)) "Settings restored" else "Clipboard has no Dynamic Islet settings", Toast.LENGTH_SHORT).show()
            }
            Divider(false)
            ButtonRow("Reset app colours and options", OneUi.colors.red) { Prefs.resetAppCustomizations() }
        }
        Section("Permissions") {
            NavRow("Notification access", value = if (Perms.notificationAccess(ctx)) "On" else "Off") { Perms.openNotificationAccess(ctx) }
            Divider(false)
            NavRow("Accessibility service", value = if (Perms.accessibility(ctx)) "On" else "Off") { Perms.openAccessibility(ctx) }
            Divider(false)
            NavRow("Unrestricted battery", value = if (Perms.batteryUnrestricted(ctx)) "On" else "Off") { Perms.requestBattery(ctx) }
            Divider(false)
            NavRow("Bluetooth device names", value = if (Perms.bluetooth(ctx)) "On" else "Off") { bt.launch(Manifest.permission.BLUETOOTH_CONNECT) }
        }
        Section("FAQ") {
            Faq("Accessibility or notification access is greyed out", "Android blocks these for apps installed from an APK. Open App info, tap ⋮ in the top corner, choose \"Allow restricted settings\", then turn them on again.")
            Divider(false)
            NavRow("Open App info") { Perms.openAppInfo(ctx) }
            Divider(false)
            Faq("The island disappears after a while", "Allow unrestricted battery use for Dynamic Islet. Some phones also have an autostart setting; turn it on.")
            Divider(false)
            Faq("The island stopped working", "Turn the Dynamic Islet accessibility service off and on again under Accessibility → Installed apps. If that doesn't help, restart the phone.")
            Divider(false)
            Faq("Notifications show twice", "Turn off \"Pop on screen\" for that app in system notification settings so only the island shows it.")
            Divider(false)
            Faq("The visualizer doesn't move", "Allow microphone permission under Appearance → Music. On Pixel phones, turn off the Adaptive Sound setting.")
        }
    }
}

@Composable
private fun Faq(q: String, a: String) {
    com.islet.app.ui.components.BaseRow(q, a)
}

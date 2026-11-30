# Dynamic Islet

A Dynamic Island–style pill for Android. It sits around your front camera and shows notifications, music, calls, timers and system events, then expands into a card when you tap it.

Written in Kotlin and Jetpack Compose. Works offline, with no account and no analytics, and never sends your notifications anywhere.

<p align="center">
  <img src="docs/screenshots/home.png" width="300" alt="Dynamic Islet home screen with the island showing a music item">
  &nbsp;&nbsp;
  <img src="docs/screenshots/position.png" width="300" alt="Position and size settings with the island outlined over the camera">
</p>

## What it shows

| | |
|---|---|
| **Music**: cover, track, seek bar, play/pause, skip, and the playing app's own buttons (like, shuffle…) | <img src="docs/screenshots/island-music.png" width="360" alt="Expanded music card"> |
| **Calls**: answer and decline from any phone app. Set Dynamic Islet as the default phone app for mute, speaker and keypad too | <img src="docs/screenshots/island-call.png" width="360" alt="Incoming call card"> |
| **Notifications**: sender, message, action buttons and an inline reply field | <img src="docs/screenshots/island-notif.png" width="360" alt="Expanded message notification with reply field"> |
| **Two at once**: a second bubble appears next to the pill when more than one item is active, like a call plus a timer | <img src="docs/screenshots/island-timer.png" width="360" alt="Call pill with a timer bubble beside it"> |

It also shows:

- timers, stopwatches, voice recording and navigation
- system events: charging, full or low battery, Bluetooth, internet, sound mode, airplane mode and power saving
- live activities on the lockscreen, as a card near the bottom of the screen

## Features

- **Gestures**: tap to expand, swipe to dismiss or move to the next item, long press for your own action. Tap outside to collapse.
- **Quick Access Apps**: with *Show always* on, tap the idle pill to open up to 6 favourite apps. Long press for a screenshot.
- **Filters**: pick which apps can use the island. Ignore persistent notifications, Do Not Disturb, the screen being off, or one-time codes. Set quiet hours.
- **Appearance**: island colour, auto colour from the app icon, per-app colours, notch style, edge rounding, pop and glow effects, fluid or quick animations.
- **Music visualizer**: bars that follow the actual audio when you grant microphone permission. The audio output is analysed; nothing is recorded.
- **Interactive status bar**: the clock and icons slide aside while the island is active.
- **Position & size**: the island centres itself on your camera. Fine-tune position, width and height while the real island stays outlined on screen.
- **Backup**: copy your settings as text and restore them on another phone.

## Install

Requires **Android 12 or newer**.

1. Download the latest APK from [Releases](https://github.com/JanoAngulo/dynamic-islet/releases/latest), or build it yourself (see [Build from source](#build-from-source)).
2. Open the APK on your phone. Allow installing from your browser or file manager if asked.
3. Open Dynamic Islet and follow the setup. It asks for:
   - **Notification access**, to see notifications and music
   - **The accessibility service**, which draws the island above other apps
   - **Unrestricted battery use**, so the system doesn't stop it in the background

> **Accessibility or Notification access is greyed out?** Android 13+ blocks these for apps installed from an APK. Go to App info → ⋮ → **Allow restricted settings**, then try again.

Optional, using [adb](https://developer.android.com/tools/adb) from a computer:

```bash
# Lets "Turn off system pop-ups" hide the system's own heads-up notifications,
# and lets the island switch itself back on after pausing for a protected app
adb shell pm grant com.islet.app android.permission.WRITE_SECURE_SETTINGS

# Shows sensitive notification content on Android 15+
adb shell appops set com.islet.app RECEIVE_SENSITIVE_NOTIFICATIONS allow
```

## How to use

1. **Try it.** On the home screen, scroll to *Try it* and tap a sample: Notification, Music, Incoming call, Timer and more. Samples end on their own after about a minute, or tap *Stop all samples*.
2. **Line it up with your camera.** Open *Position & size*. The island stays on screen with a blue outline; move the sliders until it sits evenly around the camera.
3. **Choose apps.** Open *Notifications → Apps* and pick which apps can show in the island.
4. **Make it yours.** *Appearance* has colours, animations and the music visualizer; *Behavior* has gestures, auto-hide timing and lockscreen options.

If the island disappears after a while, allow unrestricted battery use and turn on autostart if your phone has it. If it stops working, turn the Dynamic Islet accessibility service off and on again under Settings → Accessibility.

### Apps that refuse to open

Banking and e-wallet apps often won't start while any accessibility service is enabled, and show a notice about unverified accessibility services. *Behavior → Protected apps* handles this: pick those apps and the island switches itself off while they're open, then comes back when you leave. It really does turn the service off rather than hide it, so the app's check sees an honest state.

Two permissions make it seamless, both optional:

- **The adb grant above**, so the island can switch itself back on. Without it the island pauses but waits for you to tap *Resume* on its notification.
- **Usage access**, so it notices when you've closed the app. Grant it from the same settings section.

Opening a protected app from its own icon is sometimes quicker than the island can step aside, and the app still warns you. Under *Protected apps → Choose apps*, add a home screen icon for it: that icon pauses the island first and only then opens the app, so the warning never appears.

## Build from source

You need JDK 17+ and the Android SDK (Android Studio installs both).

```bash
./gradlew assembleDebug   # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug    # install on a connected phone with USB debugging on
```

Or open the folder in Android Studio and press Run.

## Project structure

| Path | Role |
|---|---|
| `data/Prefs.kt` | Every setting (typed keys and defaults), per-app and per-event options, JSON backup |
| `data/Perms.kt` | Permission checks and settings shortcuts |
| `data/A11yControl.kt` | Switches the island's own accessibility service off and on, leaving other services alone |
| `island/IslandItem.kt` | Item types: notification, media, call, live activity, system event |
| `island/IslandController.kt` | Queue, priority, focus, auto-hide timers, tap and swipe actions, sleep schedule |
| `service/NotificationListener.kt` | Turns notifications and media sessions into island items; filters |
| `service/IslandAccessibilityService.kt` | Hosts the overlay windows; tracks the foreground app, notification shade, lock state, rotation and camera cutout |
| `service/OverlayWindow.kt` | Overlay window hosting Compose content, with a touch region limited to the island |
| `service/SystemEvents.kt` | Charging, battery, Bluetooth, internet, ringer, airplane mode, power saving |
| `service/CallService.kt` | InCallService for full call control when Dynamic Islet is the default phone app |
| `service/PauseService.kt` | Waits for a protected app to close, then brings the island back |
| `ui/screens/LaunchProtectedActivity.kt` | Home screen icons that pause the island before opening a protected app |
| `ui/island/` | Compact pill, expanded cards, second bubble, Quick Access Apps, lockscreen card |
| `ui/screens/` | Onboarding, home, settings screens, app lists, dialer, in-call screen |

Paths are under `app/src/main/java/com/islet/app/`.

## Privacy

Dynamic Islet doesn't request the internet permission, so it can't send anything off your phone. There's no account and no analytics. The accessibility service is used only to draw the island, detect the app in the foreground and take a screenshot when you ask for one. Notifications stay on your phone.

Usage access, if you grant it for *Protected apps*, is read only while the island is paused, and only to see which app is in front so it knows when to come back.

## License

[MIT](LICENSE)

*Not affiliated with Apple. "Dynamic Island" is a trademark of Apple Inc.*

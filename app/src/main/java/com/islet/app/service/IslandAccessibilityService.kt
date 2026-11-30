package com.islet.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.os.PowerManager
import android.view.Gravity
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.islet.app.data.A11yControl
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.island.AudioBars
import com.islet.app.island.IslandController
import com.islet.app.island.MediaItem
import com.islet.app.ui.island.IslandOverlay
import com.islet.app.ui.island.LiveLockOverlay
import com.islet.app.ui.island.StatusShiftOverlay
import com.islet.app.ui.island.StatusShot
import android.graphics.Bitmap
import android.view.Display
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Screen geometry the island is drawn against (pixels). */
data class Geometry(
    val screenWidth: Int,
    val screenHeight: Int,
    /** Camera cutout at the top of the screen, or null when the device has none. */
    val cutout: Rect?,
    val statusBarHeight: Int,
)

class IslandAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusWin: OverlayWindow? = null
    private val statusShot = MutableStateFlow<StatusShot?>(null)
    private val shifted = MutableStateFlow(false)
    private var island: OverlayWindow? = null
    private var liveLock: OverlayWindow? = null
    private var events: SystemEvents? = null
    private val _geometry = MutableStateFlow(Geometry(1080, 2400, null, 0))

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = refreshLockState()
    }

    override fun onServiceConnected() {
        running = true
        instance = this
        geometry = _geometry
        updateGeometry()
        refreshLockState()

        // Status bar cover for "Interactive statusbar". Added first so the island draws above it.
        statusWin = OverlayWindow(this, Gravity.TOP or Gravity.START).also { w ->
            w.update { width = android.view.WindowManager.LayoutParams.MATCH_PARENT }
            w.setTouchable(false)
            w.show { StatusShiftOverlay(statusShot, shifted) }
        }

        island = OverlayWindow(this, Gravity.TOP or Gravity.CENTER_HORIZONTAL, onOutsideTouch = {
            if (Prefs[K.collapseOutside] && (IslandController.ui.value.expanded || IslandController.ui.value.quickAppsOpen)) IslandController.collapse()
        }).also { w ->
            w.show {
                IslandOverlay(
                    geometry = _geometry,
                    onTouchable = { w.setTouchable(it) },
                    onFocusable = { w.setFocusable(it) },
                    onPlacement = { gravity, x, y -> w.update { this.gravity = gravity; this.x = x; this.y = y } },
                    onTouchRegion = { w.setTouchRegion(it) },
                    onWindowBig = { big, fullWidth ->
                        w.update {
                            width = if (big || fullWidth) android.view.WindowManager.LayoutParams.MATCH_PARENT else android.view.WindowManager.LayoutParams.WRAP_CONTENT
                            height = if (big) (_geometry.value.screenHeight * 0.8f).toInt() else android.view.WindowManager.LayoutParams.WRAP_CONTENT
                        }
                    },
                )
            }
        }
        liveLock = OverlayWindow(this, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, onOutsideTouch = {
            if (IslandController.ui.value.liveLockExpanded) IslandController.liveLockExpand(false)
        }).also { w ->
            w.show {
                LiveLockOverlay(
                    geometry = _geometry,
                    onTouchable = { w.setTouchable(it) },
                    onPlacement = { y -> w.update { this.y = y } },
                )
            }
        }

        events = SystemEvents(this).also { it.start() }
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
        }, RECEIVER_EXPORTED)

        // Run the audio visualizer only while music plays and the setting is on
        scope.launch {
            combine(IslandController.ui, Prefs.version, IslandController.env) { ui, _, env ->
                Prefs[K.visualizer] && env.screenOn && ui.items.any { it is MediaItem && it.playing }
            }.collect { on -> if (on) AudioBars.start(this@IslandAccessibilityService) else AudioBars.stop() }
        }

        // Interactive statusbar: shift status bar icons aside while a new item or expanded island shows
        scope.launch {
            combine(IslandController.ui, IslandController.env, Prefs.version) { ui, env, _ ->
                Prefs[K.enabled] && Prefs[K.interactiveStatusbar] && env.screenOn && !env.locked && !env.shadeOpen &&
                    !env.landscape && env.foregroundPkg != "com.android.systemui" &&
                    (ui.expanded || IslandController.focused(ui)?.ongoing == false)
            }.distinctUntilChanged().collect { want -> if (want) shiftStatusBar() else shifted.value = false }
        }
    }

    private fun shiftStatusBar() {
        val geo = _geometry.value
        val recent = statusShot.value?.let { System.currentTimeMillis() - it.takenAt < 1500 } == true
        // Reuse a fresh capture, or one taken while our cover is still on screen (it would capture itself)
        if (recent || shifted.value) { shifted.value = true; return }
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val hw = result.hardwareBuffer
                val full = Bitmap.wrapHardwareBuffer(hw, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                hw.close()
                full ?: return
                val h = geo.statusBarHeight.coerceIn(1, full.height)
                val d = resources.displayMetrics.density
                val center = geo.cutout?.centerX() ?: (full.width / 2)
                val half = (100 * d).toInt() + Prefs[K.sizeX] / 2
                val leftW = (center - half).coerceIn(1, full.width - 2)
                val rightStart = (center + half).coerceIn(leftW + 1, full.width - 1)
                val left = Bitmap.createBitmap(full, 0, 0, leftW, h)
                val right = Bitmap.createBitmap(full, rightStart, 0, full.width - rightStart, h)
                // A row near the top sits above the icons: it is the bar's own background (app colour or wallpaper)
                val bgRow = 1.coerceAtMost(h - 1)
                val leftBg = Bitmap.createBitmap(full, 0, bgRow, leftW, 1)
                val rightBg = Bitmap.createBitmap(full, rightStart, bgRow, full.width - rightStart, 1)
                statusShot.value = StatusShot(
                    left.asImageBitmap(), right.asImageBitmap(), leftBg.asImageBitmap(), rightBg.asImageBitmap(),
                    rightStart, full.width, h, System.currentTimeMillis(),
                )
                // Only shift if the island is still active by the time the capture arrives
                if (IslandController.ui.value.expanded || IslandController.focused()?.ongoing == false) shifted.value = true
            }

            override fun onFailure(errorCode: Int) = Unit
        })
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString() ?: return
                if (pkg == "com.android.systemui" || pkg == packageName) { checkShade(); return }
                if (event.className?.toString()?.contains("Keyboard", true) == true) return
                if (maybePause(pkg)) return
                IslandController.updateEnv { it.copy(foregroundPkg = pkg) }
                checkShade()
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> checkShade()
        }
    }

    /**
     * Some apps, banking ones especially, refuse to open while any accessibility service is
     * enabled. For those the island switches itself off and leaves a watcher to turn it back on.
     * Returns true when it has done so and this service is on its way out.
     */
    private fun maybePause(pkg: String): Boolean {
        if (!Prefs[K.pauseEnabled] || pkg !in Prefs.list(K.pauseApps)) return false
        PauseService.pauseFor(this, pkg)
        // Falls back to disableSelf when the secure-settings write is refused; the island then
        // stays off until the user turns it back on by hand.
        if (!A11yControl.setEnabled(this, false)) disableSelf()
        return true
    }

    /** The notification shade counts as open when a large SystemUI window covers the screen. */
    private fun checkShade() {
        val h = _geometry.value.screenHeight
        val open = runCatching {
            windows.any { w ->
                val r = Rect().also { w.getBoundsInScreen(it) }
                w.type == AccessibilityWindowInfo.TYPE_SYSTEM && r.height() > h / 2 &&
                    w.root?.packageName == "com.android.systemui" && !getSystemService(KeyguardManager::class.java).isKeyguardLocked
            }
        }.getOrDefault(false)
        IslandController.updateEnv { it.copy(shadeOpen = open) }
    }

    private fun refreshLockState() {
        val km = getSystemService(KeyguardManager::class.java)
        val pm = getSystemService(PowerManager::class.java)
        IslandController.updateEnv { it.copy(locked = km.isKeyguardLocked, screenOn = pm.isInteractive) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGeometry()
    }

    private fun updateGeometry() {
        val wm = getSystemService(android.view.WindowManager::class.java)
        val metrics = wm.currentWindowMetrics
        val insets = metrics.windowInsets
        val cut = insets.displayCutout?.boundingRects?.firstOrNull { it.top == 0 && it.height() > 0 }
        val sb = insets.getInsets(android.view.WindowInsets.Type.statusBars()).top
        val b = metrics.bounds
        _geometry.value = Geometry(b.width(), b.height(), cut, sb)
        IslandController.updateEnv { it.copy(landscape = b.width() > b.height()) }
    }

    fun takeScreenshot() = performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        running = false
        instance = null
        runCatching { unregisterReceiver(screenReceiver) }
        events?.stop()
        AudioBars.stop()
        island?.destroy()
        statusWin?.destroy()
        liveLock?.destroy()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
        var instance: IslandAccessibilityService? = null
        var geometry: StateFlow<Geometry>? = null
    }
}

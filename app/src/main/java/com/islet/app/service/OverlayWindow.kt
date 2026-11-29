package com.islet.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** A wrap-content accessibility overlay window hosting Compose content. */
class OverlayWindow(
    private val ctx: Context,
    gravity: Int,
    private val onOutsideTouch: () -> Unit = {},
) : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        this.gravity = gravity
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        windowAnimations = 0
        // The window manager animates position changes by default. When the island window shrinks from
        // full width back to wrap-content its left edge moves, which made the pill jump to the left edge
        // and slide back to the centre.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            setCanPlayMoveAnimation(false)
        } else {
            runCatching {
                val f = WindowManager.LayoutParams::class.java.getField("privateFlags")
                f.setInt(this, f.getInt(this) or PRIVATE_FLAG_NO_MOVE_ANIMATION)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private val view = ComposeView(ctx).apply {
        setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) onOutsideTouch()
            false
        }
    }
    private var attached = false

    fun show(content: @Composable () -> Unit) {
        if (attached) return
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setContent(content)
        wm.addView(view, params)
        attached = true
    }

    fun update(block: WindowManager.LayoutParams.() -> Unit) {
        val before = WindowManager.LayoutParams().apply { copyFrom(params) }
        params.block()
        val changed = before.flags != params.flags || before.x != params.x || before.y != params.y ||
            before.gravity != params.gravity || before.width != params.width || before.height != params.height
        if (attached && changed) runCatching { wm.updateViewLayout(view, params) }
    }

    fun setTouchable(touchable: Boolean) = update {
        flags = if (touchable) flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }

    fun setFocusable(focusable: Boolean) = update {
        flags = if (focusable) flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        else flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }

    /**
     * Limits touches to [region] (window pixels); null makes the whole window touchable again.
     * Touches outside the region fall through to whatever is below. Needs Android 14; returns false
     * on older versions, where the whole window stays touchable.
     */
    fun setTouchRegion(region: Rect?): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || !attached) return false
        val root = view.rootSurfaceControl ?: return false
        // Passing null doesn't re-send insets to the window manager, so the previous region would stick.
        // "Whole window" is an explicit rect larger than any screen instead.
        root.setTouchableRegion(Region(region ?: Rect(0, 0, 100_000, 100_000)))
        return true
    }

    fun destroy() {
        if (attached) runCatching { wm.removeViewImmediate(view) }
        attached = false
        registry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }

    private companion object {
        /** Hidden WindowManager.LayoutParams.PRIVATE_FLAG_NO_MOVE_ANIMATION, for Android 12-13. */
        const val PRIVATE_FLAG_NO_MOVE_ANIMATION = 0x00000040
    }
}

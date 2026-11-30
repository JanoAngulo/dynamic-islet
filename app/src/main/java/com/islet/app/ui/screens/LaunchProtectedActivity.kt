package com.islet.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.Icon
import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.islet.app.R
import com.islet.app.data.A11yControl
import com.islet.app.island.Images
import com.islet.app.service.IslandAccessibilityService
import com.islet.app.service.PauseService

/**
 * Opens an app that refuses to run beside an accessibility service.
 *
 * Automatic pausing races the app's own check: the island only hears that an app came forward
 * once its window is up, which can be after the check has run. Going through here inverts the
 * order, switching the island off and waiting for it to actually stop before the app starts, so
 * there is nothing left for the check to find.
 */
class LaunchProtectedActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var waited = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent?.getStringExtra(EXTRA_PKG)
        if (pkg.isNullOrBlank()) { finish(); return }

        PauseService.pauseFor(this, pkg)
        if (!A11yControl.setEnabled(this, false) && IslandAccessibilityService.running) {
            // Without the secure-settings grant the island can't stand down on its own.
            Toast.makeText(this, "Allow the ADB permission to pause the island", Toast.LENGTH_LONG).show()
            launch(pkg)
            return
        }
        settle(pkg)
    }

    /** Waits for the service to actually stop, since the system unbinds it a moment after the write. */
    private fun settle(pkg: String) {
        if (!IslandAccessibilityService.running || waited >= MAX_WAIT_MS) { launch(pkg); return }
        waited += STEP_MS
        handler.postDelayed({ settle(pkg) }, STEP_MS)
    }

    private fun launch(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) Toast.makeText(this, "${Images.appLabel(this, pkg)} isn't installed", Toast.LENGTH_SHORT).show()
        else startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PKG = "pkg"
        private const val STEP_MS = 50L
        private const val MAX_WAIT_MS = 1500L

        /**
         * Offers to put an icon for [pkg] on the home screen that opens it through the pause.
         * Returns false when the launcher won't take pinned shortcuts.
         */
        fun pinShortcut(ctx: Context, pkg: String): Boolean {
            val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return false
            if (!sm.isRequestPinShortcutSupported) return false
            val icon = Images.appIcon(ctx, pkg)?.let { Icon.createWithBitmap(it) }
                ?: Icon.createWithResource(ctx, R.drawable.ic_launcher_foreground)
            val shortcut = ShortcutInfo.Builder(ctx, "launch:$pkg")
                .setShortLabel(Images.appLabel(ctx, pkg))
                .setIcon(icon)
                .setIntent(
                    Intent(ctx, LaunchProtectedActivity::class.java)
                        .setAction(Intent.ACTION_VIEW)
                        .putExtra(EXTRA_PKG, pkg),
                )
                .build()
            return runCatching { sm.requestPinShortcut(shortcut, null) }.getOrDefault(false)
        }
    }
}

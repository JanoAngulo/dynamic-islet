package com.islet.app.data

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.islet.app.service.IslandAccessibilityService

/**
 * Turns the island's own accessibility service off and on by writing the secure setting the
 * system reads. Writing it needs WRITE_SECURE_SETTINGS, granted once over adb.
 *
 * Apps that refuse to run beside an accessibility service read that same setting, so pausing
 * genuinely switches the island off rather than hiding it from the check.
 */
object A11yControl {

    private fun me(ctx: Context) = ComponentName(ctx, IslandAccessibilityService::class.java)

    /** Services the system currently has enabled. Entries it can't parse are dropped. */
    private fun enabled(ctx: Context): List<ComponentName> =
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':')
            .filter { it.isNotBlank() }
            .mapNotNull { ComponentName.unflattenFromString(it) }

    fun isEnabled(ctx: Context) = me(ctx) in enabled(ctx)

    /**
     * Adds or removes our service alone, leaving every other enabled service (a screen reader,
     * say) exactly as it was. Returns false when the write is refused for want of the permission.
     */
    fun setEnabled(ctx: Context, on: Boolean): Boolean = runCatching {
        val me = me(ctx)
        val rest = enabled(ctx).filter { it != me }
        val next = if (on) rest + me else rest
        val wrote = Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            next.joinToString(":") { it.flattenToString() },
        )
        // The master switch gates every service at once, so only clear it when none are left.
        if (wrote) {
            Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, if (next.isEmpty()) 0 else 1)
        }
        wrote
    }.getOrDefault(false)
}

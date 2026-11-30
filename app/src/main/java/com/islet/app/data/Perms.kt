package com.islet.app.data

import android.Manifest
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.islet.app.service.IslandAccessibilityService

object Perms {
    fun notificationAccess(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun accessibility(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, IslandAccessibilityService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(me, ignoreCase = true) }
    }

    fun batteryUnrestricted(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun granted(ctx: Context, perm: String) = ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
    fun audio(ctx: Context) = granted(ctx, Manifest.permission.RECORD_AUDIO)
    fun contacts(ctx: Context) = granted(ctx, Manifest.permission.READ_CONTACTS)
    fun bluetooth(ctx: Context) = granted(ctx, Manifest.permission.BLUETOOTH_CONNECT)

    fun secureSettings(ctx: Context) = granted(ctx, Manifest.permission.WRITE_SECURE_SETTINGS)

    /** Usage access lets the paused island notice when the app it stepped aside for is closed. */
    fun usageAccess(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName,
        ) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun openUsageAccess(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun grantSecureCommand(ctx: Context) = "adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS"

    /** Turns the system heads-up popups off or on. Needs WRITE_SECURE_SETTINGS (granted with adb). */
    fun setSystemHeadsUp(ctx: Context, enabled: Boolean): Boolean = runCatching {
        Settings.Global.putInt(ctx.contentResolver, "heads_up_notifications_enabled", if (enabled) 1 else 0)
    }.getOrDefault(false)

    /** App info screen, where sideloaded apps get "Allow restricted settings" (⋮ menu, Android 13+). */
    fun openAppInfo(ctx: Context) = openAppSettings(ctx)

    fun isDialer(ctx: Context) = ctx.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)
    fun dialerRoleIntent(ctx: Context): Intent = ctx.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)

    fun openNotificationAccess(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun openAccessibility(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun openAppSettings(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    @android.annotation.SuppressLint("BatteryLife")
    fun requestBattery(ctx: Context) = runCatching {
        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openNotificationSettings(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

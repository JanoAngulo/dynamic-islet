package com.islet.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.islet.app.R
import com.islet.app.data.A11yControl
import com.islet.app.data.K
import com.islet.app.data.Perms
import com.islet.app.data.Prefs

/**
 * Runs only while the island is paused for an app that refuses to open beside an accessibility
 * service. Waits for that app to leave the foreground, then turns the island back on.
 *
 * Our accessibility service is off throughout, so the foreground app has to come from usage
 * stats rather than accessibility events. Without usage access the island waits for the user to
 * tap "Resume now" on the notification instead.
 */
class PauseService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var pausedFor: String? = null

    private val poll = object : Runnable {
        override fun run() {
            if (gone()) { resume(); return }
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RESUME) { resume(); return START_NOT_STICKY }
        val pkg = intent?.getStringExtra(EXTRA_PKG) ?: run { stopSelf(); return START_NOT_STICKY }
        pausedFor = pkg
        active = true
        startForeground(NOTIF_ID, notification(pkg))
        handler.removeCallbacks(poll)
        if (Perms.usageAccess(this)) handler.postDelayed(poll, POLL_MS)
        return START_STICKY
    }

    /** True once something other than a paused app is in front. */
    private fun gone(): Boolean {
        val usm = getSystemService(UsageStatsManager::class.java) ?: return false
        val now = System.currentTimeMillis()
        var front: String? = null
        runCatching {
            val events = usm.queryEvents(now - LOOKBACK_MS, now)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = e.packageName
            }
        }
        // Nothing came forward in the window, so whatever was in front still is.
        val current = front ?: return false
        return current != pausedFor && current !in Prefs.list(K.pauseApps)
    }

    private fun resume() {
        handler.removeCallbacks(poll)
        A11yControl.setEnabled(this, true)
        active = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(pkg: String): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Island paused", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows while the island is paused for an app that blocks accessibility services."
            },
        )
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        val resume = PendingIntent.getService(
            this, 1,
            Intent(this, PauseService::class.java).setAction(ACTION_RESUME),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Island paused for $label")
            .setContentText(
                if (Perms.usageAccess(this)) "It comes back when you leave $label."
                else "Tap Resume when you're done with $label.",
            )
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Resume now", resume).build())
            .build()
    }

    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        active = false
        super.onDestroy()
    }

    companion object {
        @Volatile var active = false
        private const val CHANNEL = "pause"
        private const val NOTIF_ID = 42
        private const val POLL_MS = 700L
        private const val LOOKBACK_MS = 10_000L
        private const val EXTRA_PKG = "pkg"
        private const val ACTION_RESUME = "com.islet.app.RESUME"

        fun pauseFor(ctx: Context, pkg: String) = runCatching {
            ctx.startForegroundService(Intent(ctx, PauseService::class.java).putExtra(EXTRA_PKG, pkg))
        }.isSuccess
    }
}

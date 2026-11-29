package com.islet.app.island

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.session.MediaController
import com.islet.app.data.Event

data class ItemAction(
    val title: String,
    val intent: PendingIntent?,
    val remoteInput: RemoteInput? = null,
    val icon: Icon? = null,
    /** [icon] already loaded, so the card doesn't decode it on every recomposition. */
    val iconBitmap: Bitmap? = null,
    /** Local handler used for demo items and in-app call control. */
    val onClick: (() -> Unit)? = null,
)

/** Something the island can display. */
sealed interface IslandItem {
    val id: String
    val pkg: String
    val postedAt: Long
    /** Ongoing items stay until removed. Transient items auto-hide after the compact timeout. */
    val ongoing: Boolean
    /** Higher wins when choosing which ongoing item fills the island. */
    val priority: Int
    val accent: Int?
}

data class NotifItem(
    override val id: String,
    override val pkg: String,
    override val postedAt: Long,
    val appLabel: String,
    val title: String,
    val text: String,
    val messages: List<Pair<String, String>> = emptyList(),
    val avatar: Bitmap? = null,
    val appIcon: Bitmap? = null,
    val smallIcon: Icon? = null,
    val image: Bitmap? = null,
    val actions: List<ItemAction> = emptyList(),
    val reply: ItemAction? = null,
    val contentIntent: PendingIntent? = null,
    val sbnKey: String? = null,
    val clearable: Boolean = true,
    override val accent: Int? = null,
) : IslandItem {
    override val ongoing = false
    override val priority = 50
}

data class MediaItem(
    override val pkg: String,
    override val postedAt: Long,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val appIcon: Bitmap?,
    val playing: Boolean,
    val position: Long,
    val positionUpdatedAt: Long,
    val speed: Float,
    val duration: Long,
    val controller: MediaController?,
    val customActions: List<ItemAction> = emptyList(),
    val contentIntent: PendingIntent? = null,
    override val accent: Int? = null,
) : IslandItem {
    override val id = "media:$pkg"
    override val ongoing = true
    override val priority = 10
    fun livePosition(now: Long): Long =
        if (!playing) position else (position + ((now - positionUpdatedAt) * speed).toLong()).coerceAtMost(if (duration > 0) duration else Long.MAX_VALUE)
}

enum class CallState { RINGING, DIALING, ACTIVE, HOLDING, ENDED }

data class CallItem(
    override val id: String,
    override val pkg: String,
    override val postedAt: Long,
    val name: String,
    val number: String?,
    val photo: Bitmap?,
    val state: CallState,
    val connectedAt: Long?,
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val answer: ItemAction?,
    val decline: ItemAction?,
    val toggleMute: (() -> Unit)? = null,
    val toggleSpeaker: (() -> Unit)? = null,
    val keypad: ((Char) -> Unit)? = null,
    val contentIntent: PendingIntent? = null,
    override val accent: Int? = 0xFF34C759.toInt(),
) : IslandItem {
    override val ongoing = true
    override val priority = 100
}

enum class LiveKind(val label: String) { TIMER("Timer"), STOPWATCH("Stopwatch"), RECORDER("Recording"), NAVIGATION("Navigation") }

data class LiveItem(
    override val id: String,
    override val pkg: String,
    override val postedAt: Long,
    val kind: LiveKind,
    val title: String,
    val text: String,
    /** Chronometer base in wall-clock millis (timers count down to it, stopwatches count up from it). */
    val base: Long?,
    val countDown: Boolean,
    val appIcon: Bitmap?,
    val actions: List<ItemAction> = emptyList(),
    val contentIntent: PendingIntent? = null,
    val sbnKey: String? = null,
    override val accent: Int? = null,
) : IslandItem {
    override val ongoing = true
    override val priority = when (kind) { LiveKind.NAVIGATION -> 80; LiveKind.RECORDER -> 70; else -> 60 }
}

data class EventItem(
    val event: Event,
    override val postedAt: Long,
    val title: String,
    val subtitle: String,
    /** 0..100 for battery events, null otherwise. */
    val level: Int? = null,
    override val accent: Int?,
) : IslandItem {
    override val id = "event:${event.name}"
    override val pkg = "android"
    override val ongoing = false
    override val priority = 40
}

/** Shown in the idle pill when Quick Access Apps is enabled. */
data class QuickApp(val pkg: String, val label: String, val icon: Bitmap?)

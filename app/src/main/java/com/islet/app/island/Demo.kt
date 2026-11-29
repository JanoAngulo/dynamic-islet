package com.islet.app.island

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.islet.app.data.Event
import com.islet.app.data.Prefs

/** Sample items so every island state can be tried from the app without real events. */
object Demo {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Samples end on their own so ongoing ones (music, timers, calls) don't stay forever. */
    private fun expire(id: String, ms: Long) = handler.postDelayed({ IslandController.remove(id) }, ms)

    private fun avatar(letter: String, color: Int): Bitmap {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawCircle(48f, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.WHITE; textSize = 44f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        c.drawText(letter, 48f, 48f - (p.descent() + p.ascent()) / 2, p)
        return b
    }

    private fun cover(): Bitmap {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, 96f, 96f, 0xFFFF2D55.toInt(), 0xFF5856D6.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 96f, 96f, p)
        return b
    }

    fun notification() = IslandController.post(
        NotifItem(
            id = "demo:n:${System.currentTimeMillis()}", pkg = "demo.messages", postedAt = System.currentTimeMillis(),
            appLabel = "Messages", title = "Alex Rivera",
            text = "Are we still on for 7? Your table code is 482913.",
            avatar = avatar("A", 0xFF5856D6.toInt()),
            actions = listOf(ItemAction("Mark as read", null, onClick = {}), ItemAction("Mute", null, onClick = {})),
            reply = ItemAction("Reply", null, onClick = {}),
            accent = 0xFF34C759.toInt(),
        )
    )

    fun music() {
        val now = System.currentTimeMillis()
        IslandController.post(
            MediaItem(
                pkg = "demo.music", postedAt = now, title = "Midnight Drive", artist = "The Islanders",
                art = cover(), appIcon = null, playing = true, position = 42_000, positionUpdatedAt = now, speed = 1f,
                duration = 214_000, controller = null, accent = 0xFFFF2D55.toInt(),
            )
        )
        expire("media:demo.music", 45_000)
    }

    fun call() {
        val id = "demo:call"
        fun post(state: CallState, connectedAt: Long?, muted: Boolean = false, speaker: Boolean = false) {
            IslandController.post(
                CallItem(
                    id = id, pkg = "demo.phone", postedAt = System.currentTimeMillis(), name = "Jordan Lee", number = "+1 555 0100",
                    photo = avatar("J", 0xFFFF9500.toInt()), state = state, connectedAt = connectedAt, muted = muted, speaker = speaker,
                    answer = ItemAction("Answer", null, onClick = { post(CallState.ACTIVE, System.currentTimeMillis()) }),
                    decline = ItemAction("Decline", null, onClick = { IslandController.remove(id) }),
                    toggleMute = { val c = current(id); if (c != null) post(c.state, c.connectedAt, !c.muted, c.speaker) },
                    toggleSpeaker = { val c = current(id); if (c != null) post(c.state, c.connectedAt, c.muted, !c.speaker) },
                    keypad = {},
                )
            )
        }
        post(CallState.RINGING, null)
        IslandController.expand(id)
        handler.postDelayed({ if (current(id)?.state == CallState.RINGING) IslandController.remove(id) }, 30_000)
        expire(id, 90_000)
    }

    private fun current(id: String) = IslandController.ui.value.items.find { it.id == id } as? CallItem

    fun timer() = expire("demo:timer", 60_000).also { postTimer() }

    private fun postTimer() = IslandController.post(
        LiveItem("demo:timer", "demo.clock", System.currentTimeMillis(), LiveKind.TIMER, "Timer", "Pasta",
            System.currentTimeMillis() + 60_000, true, null,
            actions = listOf(ItemAction("Pause", null, onClick = {}), ItemAction("Cancel", null, onClick = { IslandController.remove("demo:timer") })))
    )

    fun stopwatch() = expire("demo:sw", 45_000).also { postStopwatch() }

    private fun postStopwatch() = IslandController.post(
        LiveItem("demo:sw", "demo.clock", System.currentTimeMillis(), LiveKind.STOPWATCH, "Stopwatch", "Lap 1",
            System.currentTimeMillis(), false, null)
    )

    fun recorder() = expire("demo:rec", 45_000).also { postRecorder() }

    private fun postRecorder() = IslandController.post(
        LiveItem("demo:rec", "demo.recorder", System.currentTimeMillis(), LiveKind.RECORDER, "Recording", "Voice memo 12",
            System.currentTimeMillis(), false, null,
            actions = listOf(ItemAction("Stop", null, onClick = { IslandController.remove("demo:rec") })))
    )

    fun navigation() = expire("demo:nav", 45_000).also { postNavigation() }

    private fun postNavigation() = IslandController.post(
        LiveItem("demo:nav", "demo.maps", System.currentTimeMillis(), LiveKind.NAVIGATION, "Turn right in 200 m", "Bonifacio Ave · 12 min",
            null, false, null)
    )

    fun event(e: Event) {
        val (title, sub, level) = when (e) {
            Event.CHARGING -> Triple("54%", "Charging", 54)
            Event.FULL -> Triple("100%", "Fully charged", 100)
            Event.LOW -> Triple("14%", "Low battery", 14)
            Event.POWER_SAVE -> Triple("On", "Power saving", null)
            Event.BLUETOOTH -> Triple("Connected", "Wireless earbuds", null)
            Event.INTERNET -> Triple("Connected", "Wi-Fi", null)
            Event.RINGER -> Triple("Silent", "Sound mode", null)
            Event.AIRPLANE -> Triple("On", "Airplane mode", null)
        }
        IslandController.post(EventItem(e, System.currentTimeMillis(), title, sub, level, Prefs.eventColor(e)))
    }

    fun clearAll() {
        handler.removeCallbacksAndMessages(null)
        IslandController.removeWhere { it.id.startsWith("demo:") || it.pkg.startsWith("demo.") || it is EventItem }
    }
}

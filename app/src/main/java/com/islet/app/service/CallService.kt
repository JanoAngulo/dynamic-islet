package com.islet.app.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.islet.app.island.CallItem
import com.islet.app.island.CallState
import com.islet.app.island.IslandController
import com.islet.app.island.ItemAction
import com.islet.app.ui.screens.InCallActivity

/**
 * Active only while Dynamic Islet is the default dialer ("Call popup" setting).
 * Feeds full call control (answer, decline, mute, speaker, keypad) into the island.
 */
class CallService : InCallService() {

    private val callbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCreate() {
        super.onCreate()
        instance = this
        active = true
    }

    override fun onDestroy() {
        active = false
        instance = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        val cb = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = publish(call)
            override fun onDetailsChanged(call: Call, details: Call.Details) = publish(call)
        }
        call.registerCallback(cb)
        callbacks[call] = cb
        publish(call)
        // If the island overlay is not running, fall back to a full-screen call UI
        if (!IslandAccessibilityService.running) {
            startActivity(Intent(this, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let { call.unregisterCallback(it) }
        IslandController.remove(idOf(call))
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        callbacks.keys.forEach { publish(it) }
    }

    private fun idOf(call: Call) = "call:${System.identityHashCode(call)}"

    private fun publish(call: Call) {
        val state = when (call.details.state) {
            Call.STATE_RINGING -> CallState.RINGING
            Call.STATE_DIALING, Call.STATE_CONNECTING -> CallState.DIALING
            Call.STATE_ACTIVE -> CallState.ACTIVE
            Call.STATE_HOLDING -> CallState.HOLDING
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> CallState.ENDED
            else -> CallState.DIALING
        }
        if (state == CallState.ENDED) { IslandController.remove(idOf(call)); return }
        val number = call.details.handle?.schemeSpecificPart
        val contact = number?.let { lookup(this, it) }
        val audio = callAudioState
        IslandController.post(
            CallItem(
                id = idOf(call), pkg = packageName, postedAt = call.details.creationTimeMillis,
                name = contact?.first ?: call.details.callerDisplayName?.takeIf { it.isNotBlank() } ?: number ?: "Unknown number",
                number = number, photo = contact?.second, state = state,
                connectedAt = call.details.connectTimeMillis.takeIf { it > 0 },
                muted = audio?.isMuted == true,
                speaker = audio?.route == CallAudioState.ROUTE_SPEAKER,
                answer = if (state == CallState.RINGING) ItemAction("Answer", null, onClick = { call.answer(VideoProfile.STATE_AUDIO_ONLY) }) else null,
                decline = ItemAction(if (state == CallState.RINGING) "Decline" else "Hang up", null, onClick = {
                    if (state == CallState.RINGING) call.reject(false, null) else call.disconnect()
                }),
                toggleMute = { setMuted(!(callAudioState?.isMuted ?: false)) },
                toggleSpeaker = {
                    val onSpeaker = callAudioState?.route == CallAudioState.ROUTE_SPEAKER
                    setAudioRoute(if (onSpeaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                },
                keypad = { c -> call.playDtmfTone(c); call.stopDtmfTone() },
            )
        )
    }

    companion object {
        @Volatile var active = false
        var instance: CallService? = null

        fun lookup(ctx: Context, number: String): Pair<String, Bitmap?>? {
            if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            return runCatching {
                ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI), null, null, null)?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    val name = c.getString(0)
                    val photo = c.getString(1)?.let { p ->
                        ctx.contentResolver.openInputStream(Uri.parse(p))?.use { BitmapFactory.decodeStream(it) }
                    }
                    name to photo
                }
            }.getOrNull()
        }
    }
}

package com.islet.app.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.Person
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.islet.app.data.K
import com.islet.app.data.NotifType
import com.islet.app.data.Prefs
import com.islet.app.island.CallItem
import com.islet.app.island.CallState
import com.islet.app.island.IslandController
import com.islet.app.island.Images
import com.islet.app.island.Images.toBitmap
import com.islet.app.island.ItemAction
import com.islet.app.island.LiveItem
import com.islet.app.island.LiveKind
import com.islet.app.island.MediaItem
import com.islet.app.island.NotifItem

class NotificationListener : NotificationListenerService() {

    private var sessions: MediaSessionManager? = null
    private val controllers = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> syncSessions(list.orEmpty()) }

    override fun onListenerConnected() {
        connected = true
        IslandController.cancelNotification = { key -> runCatching { cancelNotification(key) } }
        runCatching { activeNotifications?.forEach { handle(it, initial = true) } }
        sessions = getSystemService(MediaSessionManager::class.java)
        val cn = ComponentName(this, NotificationListener::class.java)
        runCatching {
            sessions?.addOnActiveSessionsChangedListener(sessionsListener, cn)
            syncSessions(sessions?.getActiveSessions(cn).orEmpty())
        }
    }

    override fun onListenerDisconnected() {
        connected = false
        IslandController.cancelNotification = null
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsListener) }
        controllers.values.forEach { (c, cb) -> c.unregisterCallback(cb) }
        controllers.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn, initial = false)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        IslandController.remove(idOf(sbn))
    }

    private fun idOf(sbn: StatusBarNotification) = "n:${sbn.key}"

    // ------------------------------------------------------------------ notifications

    private fun handle(sbn: StatusBarNotification, initial: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val x = n.extras
        if (x.containsKey(Notification.EXTRA_MEDIA_SESSION)) return // handled through media sessions

        // Calls (from any dialer) unless our own InCallService already drives the island
        if (n.category == Notification.CATEGORY_CALL || x.containsKey(Notification.EXTRA_CALL_TYPE)) {
            if (!CallService.active) postCall(sbn)
            return
        }

        val chrono = x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
        val navigation = n.category == Notification.CATEGORY_NAVIGATION || sbn.packageName in NAV_APPS
        if ((chrono && sbn.isOngoing) || (navigation && sbn.isOngoing)) {
            postLive(sbn, navigation)
            return
        }

        if (initial) return // do not pop old notifications when the service connects
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (!passesFilters(sbn)) return
        postNotif(sbn)
    }

    private fun passesFilters(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName
        // App allow list (+ auto add new apps)
        val allowed = Prefs.list(K.allowedApps)
        if (pkg !in allowed) {
            val seen = Prefs.list(K.seenApps)
            if (Prefs[K.autoAddApps] && pkg !in seen) {
                Prefs.toggleIn(K.allowedApps, pkg, true)
                Prefs.toggleIn(K.seenApps, pkg, true)
            } else return false
        }
        if (Prefs[K.ignoreOngoing] && sbn.isOngoing) return false
        if (Prefs[K.ignoreScreenOff] && !getSystemService(PowerManager::class.java).isInteractive) return false
        if (Prefs[K.ignoreUnlocked] && !getSystemService(KeyguardManager::class.java).isKeyguardLocked) return false
        if (Prefs[K.ignoreDnd] && getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return false
        if (IslandController.isSleeping()) return false
        if (Prefs[K.ignoreSensitive] && looksSensitive(sbn)) return false

        // Allowed notification types for this app
        val types = Prefs.appTypes(pkg)
        val ranking = Ranking().takeIf { currentRanking.getRanking(sbn.key, it) }
        val channel = ranking?.channel
        val silent = channel != null && channel.importance <= NotificationManager.IMPORTANCE_LOW
        val ring = channel?.sound != null && !silent
        val vibrate = channel?.shouldVibrate() == true && !ring && !silent
        val alertOk = when {
            silent -> NotifType.SILENT in types
            ring -> NotifType.RING in types
            vibrate -> NotifType.VIBRATE in types
            else -> NotifType.RING in types || NotifType.VIBRATE in types
        }
        if (!alertOk) return false
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(sbn.notification)
        if (style != null) {
            if (style.isGroupConversation && NotifType.GROUPS !in types) return false
            if (!style.isGroupConversation && NotifType.PERSONS !in types) return false
        }
        return true
    }

    private fun looksSensitive(sbn: StatusBarNotification): Boolean {
        val x = sbn.notification.extras
        val text = "${x.getCharSequence(Notification.EXTRA_TITLE)} ${x.getCharSequence(Notification.EXTRA_TEXT)}"
        if (text.contains("sensitive notification content hidden", ignoreCase = true)) return true
        return Regex("""\b\d{4,8}\b""").containsMatchIn(text) &&
            Regex("""(code|otp|password|verification|pin|passcode)""", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private fun postNotif(sbn: StatusBarNotification) {
        val n = sbn.notification
        val x = n.extras
        val pkg = sbn.packageName
        val appIcon = Images.appIcon(this, pkg)
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)

        var messages = style?.messages?.takeLast(6)?.map { (it.person?.name ?: "").toString() to (it.text ?: "").toString() }.orEmpty()
        if (Prefs[K.reverseOrder]) messages = messages.reversed()
        val title = (style?.conversationTitle ?: x.getCharSequence(Notification.EXTRA_TITLE) ?: Images.appLabel(this, pkg)).toString()
        val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString()

        val avatar: Bitmap? = when (Prefs[K.iconSource]) {
            0 -> (style?.messages?.lastOrNull()?.person?.icon?.toIcon(this)?.toBitmap(this)) ?: n.getLargeIcon()?.toBitmap(this)
            else -> null
        }
        val image: Bitmap? = if (!Prefs[K.showImages]) null else {
            @Suppress("DEPRECATION")
            (x.get(Notification.EXTRA_PICTURE) as? Bitmap)
                ?: (if (Build.VERSION.SDK_INT >= 31) (x.getParcelable(Notification.EXTRA_PICTURE_ICON, Icon::class.java))?.toBitmap(this) else null)
        }

        val actions = n.actions.orEmpty().filter { it.remoteInputs.isNullOrEmpty() }.take(3).map { a ->
            ItemAction(a.title?.toString() ?: "", a.actionIntent, icon = a.getIcon())
        }
        val reply = if (!Prefs[K.inlineReply]) null else n.actions.orEmpty().firstOrNull { a ->
            a.remoteInputs?.any { it.allowFreeFormInput } == true
        }?.let { a -> ItemAction(a.title?.toString() ?: "Reply", a.actionIntent, a.remoteInputs!!.first { it.allowFreeFormInput }) }

        IslandController.post(
            NotifItem(
                id = idOf(sbn), pkg = pkg, postedAt = sbn.postTime,
                appLabel = Images.appLabel(this, pkg),
                title = title, text = text, messages = messages,
                avatar = avatar, appIcon = appIcon, smallIcon = n.smallIcon,
                image = image, actions = actions, reply = reply,
                contentIntent = n.contentIntent, sbnKey = sbn.key, clearable = sbn.isClearable,
                accent = Images.accentFor(this, pkg, appIcon),
            )
        )
    }

    private fun postCall(sbn: StatusBarNotification) {
        val n = sbn.notification
        val x = n.extras
        val type = x.getInt(Notification.EXTRA_CALL_TYPE, 0) // 1 incoming, 2 ongoing, 3 screening
        val person: Person? = if (Build.VERSION.SDK_INT >= 33) x.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java) else null
        val name = person?.name?.toString() ?: x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Call"
        val answer = (if (Build.VERSION.SDK_INT >= 33) x.getParcelable(Notification.EXTRA_ANSWER_INTENT, android.app.PendingIntent::class.java) else null)
        val decline = (if (Build.VERSION.SDK_INT >= 33) (x.getParcelable(Notification.EXTRA_DECLINE_INTENT, android.app.PendingIntent::class.java)
            ?: x.getParcelable(Notification.EXTRA_HANG_UP_INTENT, android.app.PendingIntent::class.java)) else null)
        val ringing = type == 1 || type == 3 || (type == 0 && answer != null)
        IslandController.post(
            CallItem(
                id = idOf(sbn), pkg = sbn.packageName, postedAt = sbn.postTime,
                name = name, number = null,
                photo = person?.icon?.toBitmap(this) ?: n.getLargeIcon()?.toBitmap(this),
                state = if (ringing) CallState.RINGING else CallState.ACTIVE,
                connectedAt = if (ringing) null else n.`when`.takeIf { it > 0 },
                answer = answer?.let { ItemAction("Answer", it) },
                decline = decline?.let { ItemAction(if (ringing) "Decline" else "Hang up", it) },
                contentIntent = n.contentIntent,
            )
        )
    }

    private fun postLive(sbn: StatusBarNotification, navigation: Boolean) {
        val n = sbn.notification
        val x = n.extras
        val pkg = sbn.packageName
        val countDown = x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        val kind = when {
            navigation -> LiveKind.NAVIGATION
            RECORDER_HINTS.any { pkg.contains(it, true) } -> LiveKind.RECORDER
            countDown -> LiveKind.TIMER
            else -> LiveKind.STOPWATCH
        }
        val appIcon = Images.appIcon(this, pkg)
        IslandController.post(
            LiveItem(
                id = idOf(sbn), pkg = pkg, postedAt = sbn.postTime, kind = kind,
                title = (x.getCharSequence(Notification.EXTRA_TITLE) ?: kind.label).toString(),
                text = (x.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString(),
                base = if (x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) n.`when` else null,
                countDown = countDown,
                appIcon = appIcon,
                actions = n.actions.orEmpty().take(2).map { ItemAction(it.title?.toString() ?: "", it.actionIntent) },
                contentIntent = n.contentIntent, sbnKey = sbn.key,
                accent = Images.accentFor(this, pkg, appIcon) ?: when (kind) {
                    LiveKind.RECORDER -> 0xFFFF3B30.toInt()
                    LiveKind.NAVIGATION -> 0xFF0A84FF.toInt()
                    else -> 0xFFFF9F0A.toInt()
                },
            )
        )
    }

    // -------------------------------------------------------------------------- media

    private fun syncSessions(list: List<MediaController>) {
        val tokens = list.map { it.packageName }.toSet()
        controllers.keys.filter { it !in tokens }.forEach { pkg ->
            controllers.remove(pkg)?.let { (c, cb) -> c.unregisterCallback(cb) }
            IslandController.remove("media:$pkg")
        }
        list.forEach { c ->
            if (controllers.containsKey(c.packageName)) return@forEach
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia(c)
                override fun onPlaybackStateChanged(state: PlaybackState?) = publishMedia(c)
                override fun onSessionDestroyed() { IslandController.remove("media:${c.packageName}") }
            }
            c.registerCallback(cb)
            controllers[c.packageName] = c to cb
            publishMedia(c)
        }
    }

    private fun publishMedia(c: MediaController) {
        val md = c.metadata ?: return
        val st = c.playbackState ?: return
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return
        val playing = st.state == PlaybackState.STATE_PLAYING || st.state == PlaybackState.STATE_BUFFERING
        val existing = IslandController.ui.value.items.any { it.id == "media:${c.packageName}" }
        if (!playing && !existing) return
        val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val appIcon = Images.appIcon(this, c.packageName)
        val custom = if (!Prefs[K.mediaAppActions]) emptyList() else st.customActions.take(4).map { a ->
            ItemAction(
                a.name.toString(), null,
                icon = Icon.createWithResource(c.packageName, a.icon),
                iconBitmap = Images.actionIcon(this, c.packageName, a.icon),
                onClick = { c.transportControls.sendCustomAction(a, a.extras) },
            )
        }
        // Convert the session's elapsed-realtime position timestamp to wall-clock
        val updatedAt = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - st.lastPositionUpdateTime)
        IslandController.post(
            MediaItem(
                pkg = c.packageName, postedAt = System.currentTimeMillis(),
                title = title,
                artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
                art = art, appIcon = appIcon, playing = playing,
                position = st.position, positionUpdatedAt = updatedAt, speed = if (playing) st.playbackSpeed else 0f,
                duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
                controller = c, customActions = custom, contentIntent = c.sessionActivity,
                accent = Prefs.appColor(c.packageName) ?: Images.dominantColor(art) ?: Images.dominantColor(appIcon),
            )
        )
    }

    companion object {
        @Volatile var connected = false
        private val NAV_APPS = setOf("com.google.android.apps.maps", "com.waze", "com.here.app.maps", "net.osmand", "com.sygic.aura")
        private val RECORDER_HINTS = listOf("recorder", "voicenote", "soundrecorder", "voicerecorder")
    }
}

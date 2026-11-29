package com.islet.app.island

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.data.TapAction
import com.islet.app.data.Timeouts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

/** Device state reported by the accessibility service. */
data class Env(
    val foregroundPkg: String? = null,
    val shadeOpen: Boolean = false,
    val locked: Boolean = false,
    val screenOn: Boolean = true,
    val landscape: Boolean = false,
)

data class IslandUi(
    val items: List<IslandItem> = emptyList(),
    val focusId: String? = null,
    val expanded: Boolean = false,
    val quickAppsOpen: Boolean = false,
    /** Ongoing items the user hid; they come back when their content changes. */
    val hidden: Set<String> = emptySet(),
    val glowTick: Int = 0,
    val glowColor: Int? = null,
    val popTick: Int = 0,
    val liveLockHidden: Boolean = false,
    val liveLockExpanded: Boolean = false,
    val liveLockIndex: Int = 0,
    /** The Position & size screen is open: keep the island on screen so changes are visible. */
    val positionPreview: Boolean = false,
)

object IslandController {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val hideJobs = mutableMapOf<String, Job>()
    private var collapseJob: Job? = null

    private val _ui = MutableStateFlow(IslandUi())
    val ui: StateFlow<IslandUi> = _ui
    private val _env = MutableStateFlow(Env())
    val env: StateFlow<Env> = _env

    /** Set by NotificationListener while connected. */
    var cancelNotification: ((String) -> Unit)? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    fun updateEnv(f: (Env) -> Env) {
        val before = _env.value
        _env.update(f)
        val after = _env.value
        if (!before.screenOn && after.screenOn) _ui.update { it.copy(liveLockHidden = false) }
        if (before.locked && !after.locked) _ui.update { it.copy(liveLockExpanded = false) }
    }

    // ---------------------------------------------------------------- posting

    fun post(item: IslandItem) {
        val existing = _ui.value.items.find { it.id == item.id }
        val isNew = existing == null || (item is NotifItem && existing is NotifItem && existing.text != item.text)
        _ui.update { s ->
            val list = s.items.filterNot { it.id == item.id } + item
            s.copy(
                items = list,
                hidden = if (isNew) s.hidden - item.id else s.hidden,
                glowTick = if (isNew && !item.ongoing) s.glowTick + 1 else s.glowTick,
                glowColor = if (isNew && !item.ongoing) item.accent else s.glowColor,
                popTick = if (existing == null) s.popTick + 1 else s.popTick,
                focusId = if (isNew && !item.ongoing) item.id else s.focusId,
            )
        }
        val autoExpand = item is NotifItem && isNew && Prefs.appAutoExpand(item.pkg)
        if (autoExpand) expand(item.id)
        scheduleHide(item)
    }

    fun remove(id: String) {
        hideJobs.remove(id)?.cancel()
        _ui.update { s ->
            val list = s.items.filterNot { it.id == id }
            s.copy(
                items = list,
                focusId = s.focusId.takeIf { it != id },
                expanded = s.expanded && list.isNotEmpty(),
            )
        }
    }

    fun removeWhere(pred: (IslandItem) -> Boolean) = _ui.value.items.filter(pred).forEach { remove(it.id) }

    private fun scheduleHide(item: IslandItem) {
        hideJobs.remove(item.id)?.cancel()
        val transient = !item.ongoing || (item is MediaItem && !item.playing)
        if (!transient) return
        val secs = Timeouts.seconds(Prefs[K.compactTimeout])
        if (secs < 0) return
        hideJobs[item.id] = scope.launch {
            delay(secs * 1000L)
            // never pull an item out from under the user while it is expanded
            while (_ui.value.expanded && focused()?.id == item.id) delay(1000)
            remove(item.id)
        }
    }

    // --------------------------------------------------------------- derived

    /** Items eligible to show right now, after visibility rules. */
    fun visibleItems(s: IslandUi = _ui.value, e: Env = _env.value): List<IslandItem> {
        if (!Prefs[K.enabled]) return emptyList()
        return s.items.filter { it.id !in s.hidden }
            .filterNot { Prefs[K.hideInForeground] && it !is CallItem && it.pkg == e.foregroundPkg }
            .sortedWith(compareByDescending<IslandItem> { if (it.ongoing) 0 else 1 }
                .thenByDescending { if (it.ongoing) it.priority else 0 }
                .thenByDescending { it.postedAt })
    }

    fun focused(s: IslandUi = _ui.value): IslandItem? {
        val vis = visibleItems(s)
        // call always wins
        vis.firstOrNull { it is CallItem }?.let { return it }
        return vis.find { it.id == s.focusId } ?: vis.firstOrNull()
    }

    fun secondary(s: IslandUi = _ui.value): IslandItem? {
        if (!Prefs[K.twoPopups]) return null
        val f = focused(s) ?: return null
        return visibleItems(s).firstOrNull { it.id != f.id }
    }

    // ------------------------------------------------------------ interaction

    fun touch() {
        collapseJob?.cancel()
        if (!_ui.value.expanded) return
        val secs = Timeouts.seconds(Prefs[K.expandedTimeout])
        if (secs < 0) return
        collapseJob = scope.launch { delay(secs * 1000L); collapse() }
    }

    fun expand(id: String? = null) {
        _ui.update { it.copy(expanded = true, quickAppsOpen = false, focusId = id ?: it.focusId) }
        touch()
    }

    fun collapse() {
        collapseJob?.cancel()
        _ui.update { it.copy(expanded = false, quickAppsOpen = false) }
        focused()?.let { scheduleHide(it) }
    }

    fun setPositionPreview(on: Boolean) = _ui.update { it.copy(positionPreview = on) }

    fun toggleQuickApps() {
        _ui.update { it.copy(quickAppsOpen = !it.quickAppsOpen, expanded = false) }
    }

    fun perform(action: TapAction, item: IslandItem?) {
        when (action) {
            TapAction.OPEN -> item?.let { open(it) }
            TapAction.EXPAND -> if (item != null) expand(item.id) else if (Prefs[K.quickApps]) toggleQuickApps()
            TapAction.HIDE -> item?.let { hide(it) }
            TapAction.CLEAR -> item?.let { clear(it) }
            TapAction.QUICK_APPS -> toggleQuickApps()
        }
    }

    fun hide(item: IslandItem) {
        if (item.ongoing) _ui.update { it.copy(hidden = it.hidden + item.id, expanded = false) }
        else remove(item.id)
    }

    fun clear(item: IslandItem) {
        when (item) {
            is NotifItem -> item.sbnKey?.let { k -> if (item.clearable) cancelNotification?.invoke(k) }
            is LiveItem -> item.sbnKey?.let { k -> cancelNotification?.invoke(k) }
            is MediaItem -> item.controller?.transportControls?.stop()
            is CallItem -> item.decline?.let { fire(it) }
            else -> Unit
        }
        remove(item.id)
    }

    fun next() {
        val vis = visibleItems()
        if (vis.size < 2) return
        val cur = focused() ?: return
        val idx = vis.indexOfFirst { it.id == cur.id }
        _ui.update { it.copy(focusId = vis[(idx + 1) % vis.size].id) }
        touch()
    }

    fun open(item: IslandItem) {
        val pi = when (item) {
            is NotifItem -> item.contentIntent
            is MediaItem -> item.contentIntent
            is LiveItem -> item.contentIntent
            is CallItem -> item.contentIntent
            else -> null
        }
        if (pi != null) send(pi) else launchPackage(item.pkg)
        collapse()
        if (!item.ongoing) remove(item.id)
    }

    fun launchPackage(pkg: String) {
        if (pkg == "android") return
        app.packageManager.getLaunchIntentForPackage(pkg)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(it) }
        }
    }

    fun send(pi: PendingIntent, fill: Intent? = null) {
        val opts = ActivityOptions.makeBasic().apply {
            if (android.os.Build.VERSION.SDK_INT >= 34)
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
        runCatching { pi.send(app, 0, fill, null, null, null, opts.toBundle()) }
    }

    fun fire(action: ItemAction) {
        action.onClick?.let { it(); return }
        action.intent?.let { send(it) }
    }

    fun reply(item: NotifItem, text: String) {
        val r = item.reply ?: return
        val ri = r.remoteInput
        if (r.onClick != null || ri == null || r.intent == null) { Toast.makeText(app, "Sent: $text", Toast.LENGTH_SHORT).show(); remove(item.id); return }
        val intent = Intent()
        val bundle = android.os.Bundle().apply { putCharSequence(ri.resultKey, text) }
        android.app.RemoteInput.addResultsToIntent(arrayOf(ri), intent, bundle)
        send(r.intent, intent)
        remove(item.id)
    }

    /** Long-press on expanded popup: copy a code, phone number or email found in the text. */
    fun copyCode(item: IslandItem): Boolean {
        val text = when (item) {
            is NotifItem -> "${item.title} ${item.text}"
            is CallItem -> item.number.orEmpty()
            else -> return false
        }
        val found = Regex("""\b\d{4,8}\b""").find(text)?.value
            ?: Regex("""[\w.+-]+@[\w-]+\.[\w.]+""").find(text)?.value
            ?: Regex("""\+?\d[\d ()-]{6,}\d""").find(text)?.value
            ?: return false
        val cm = app.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Dynamic Islet", found))
        Toast.makeText(app, "Copied: $found", Toast.LENGTH_SHORT).show()
        return true
    }

    // ---------------------------------------------------------- live on lock

    fun liveLockItems(): List<IslandItem> {
        if (!Prefs[K.liveLock]) return emptyList()
        return _ui.value.items.filter {
            when (it) {
                is MediaItem -> Prefs[K.llMusic]
                is LiveItem -> when (it.kind) {
                    LiveKind.TIMER, LiveKind.STOPWATCH -> Prefs[K.llTimer]
                    LiveKind.RECORDER -> Prefs[K.llRecorder]
                    LiveKind.NAVIGATION -> Prefs[K.llNavi]
                }
                else -> false
            }
        }.sortedByDescending { it.priority }
    }

    fun liveLockExpand(v: Boolean) = _ui.update { it.copy(liveLockExpanded = v) }
    fun liveLockHide() = _ui.update { it.copy(liveLockHidden = true, liveLockExpanded = false) }
    fun liveLockNext() = _ui.update { it.copy(liveLockIndex = it.liveLockIndex + 1) }

    // ---------------------------------------------------------------- rules

    fun isSleeping(): Boolean {
        if (!Prefs[K.sleepEnabled]) return false
        val c = Calendar.getInstance()
        val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val start = Prefs[K.sleepStart]
        val end = Prefs[K.sleepEnd]
        return if (start <= end) now in start until end else now >= start || now < end
    }
}

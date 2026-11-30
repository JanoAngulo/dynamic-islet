package com.islet.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

sealed class Key<T>(val name: String, val default: T)
class BoolKey(name: String, default: Boolean) : Key<Boolean>(name, default)
class IntKey(name: String, default: Int, val min: Int = Int.MIN_VALUE, val max: Int = Int.MAX_VALUE) : Key<Int>(name, default)
class StrKey(name: String, default: String) : Key<String>(name, default)

/** Every user setting. Grouped like the settings screens. */
object K {
    // Master
    val enabled = BoolKey("enabled", true)
    val onboarded = BoolKey("onboarded", false)

    // Notifications
    val allowedApps = StrKey("allowedApps", "")          // comma separated packages
    val autoAddApps = BoolKey("autoAddApps", false)
    val seenApps = StrKey("seenApps", "")                // apps the user has already decided on
    val allowedEvents = StrKey("allowedEvents", Event.entries.joinToString(",") { it.name })
    val showAll = BoolKey("showAll", false)              // false = latest only
    val ignoreScreenOff = BoolKey("ignoreScreenOff", true)
    val ignoreOngoing = BoolKey("ignoreOngoing", true)
    val ignoreDnd = BoolKey("ignoreDnd", false)
    val ignoreSensitive = BoolKey("ignoreSensitive", true)
    val ignoreUnlocked = BoolKey("ignoreUnlocked", false)
    val sleepEnabled = BoolKey("sleepEnabled", false)
    val sleepStart = IntKey("sleepStart", 22 * 60, 0, 1439)  // minutes of day
    val sleepEnd = IntKey("sleepEnd", 7 * 60, 0, 1439)

    // Behavior
    val twoPopups = BoolKey("twoPopups", true)
    val hideInForeground = BoolKey("hideInForeground", true)
    val landscapeMode = IntKey("landscapeMode", 1)       // 0 off, 1 at camera, 2 top
    val showAlways = BoolKey("showAlways", false)
    val quickApps = BoolKey("quickApps", false)
    val quickAppsList = StrKey("quickAppsList", "")
    val showOnLockscreen = BoolKey("showOnLockscreen", false)
    val hideWithShade = BoolKey("hideWithShade", false)
    val compactTimeout = IntKey("compactTimeout", 4, 0, Timeouts.steps.lastIndex)
    val expandedTimeout = IntKey("expandedTimeout", 7, 0, Timeouts.steps.lastIndex)
    val collapseOutside = BoolKey("collapseOutside", true)
    val tapAction = IntKey("tapAction", TapAction.EXPAND.ordinal)
    val longPressAction = IntKey("longPressAction", TapAction.OPEN.ordinal)
    val swipeCompactDismiss = BoolKey("swipeCompactDismiss", false)
    val expandedLongPress = IntKey("expandedLongPress", 2) // 0 off, 1 clear, 2 copy code
    val swipeLeft = IntKey("swipeLeft", 1)                 // 0 off, 1 clear, 2 next
    val swipeRight = IntKey("swipeRight", 2)
    val inlineReply = BoolKey("inlineReply", true)
    val callPopup = BoolKey("callPopup", false)
    val pauseEnabled = BoolKey("pauseEnabled", false)    // step aside for apps that block accessibility services
    val pauseApps = StrKey("pauseApps", "com.globe.gcash.android")

    // Appearance
    val notchStyle = BoolKey("notchStyle", false)
    val actionBg = BoolKey("actionBg", true)
    val fastAnim = BoolKey("fastAnim", false)
    val premiumAnim = BoolKey("premiumAnim", true)
    val popEffect = BoolKey("popEffect", true)
    val glowEffect = IntKey("glowEffect", 2)               // 0 off, 1 background, 2 border
    val interactiveStatusbar = BoolKey("interactiveStatusbar", false)
    val blockHeadsUp = BoolKey("blockHeadsUp", false)      // needs WRITE_SECURE_SETTINGS via adb
    val reverseOrder = BoolKey("reverseOrder", false)
    val showImages = BoolKey("showImages", true)
    val maxLines = IntKey("maxLines", 6, 0, 20)
    val defaultColor = IntKey("defaultColor", 0xFF000000.toInt())
    val autoColor = IntKey("autoColor", 0)                 // 0 off,1 border(dark),2 border app,3 bg app,4 material you
    val visualizer = BoolKey("visualizer", true)
    val visualizerColor = IntKey("visualizerColor", 0)     // 0 album cover, 1 multicolor, 2 white
    val mediaAppActions = BoolKey("mediaAppActions", false)
    val iconSource = IntKey("iconSource", 0)               // 0 contact/cover, 1 app icon, 2 small icon

    // Position & size
    val alignment = IntKey("alignment", 0)                 // 0 center, 1 left
    val offsetX = IntKey("offsetX", 0, -200, 200)
    val offsetY = IntKey("offsetY", 0, -200, 200)
    val sizeX = IntKey("sizeX", 0, -50, 300)
    val sizeY = IntKey("sizeY", 0, -50, 300)
    val rounding = IntKey("rounding", 100, 0, 100)         // 100 = fully rounded pill
    val maxWidth = IntKey("maxWidth", 100, 50, 100)

    // Lockscreen live activities
    val liveLock = BoolKey("liveLock", false)
    val llMusic = BoolKey("llMusic", true)
    val llTimer = BoolKey("llTimer", true)
    val llRecorder = BoolKey("llRecorder", true)
    val llNavi = BoolKey("llNavi", true)
    val llAuto = BoolKey("llAuto", true)
    val llBottom = IntKey("llBottom", 34, 0, 250)
    val llWidth = IntKey("llWidth", 58, 40, 90)
    val llHeight = IntKey("llHeight", 54, 44, 80)

    val all: List<Key<*>> by lazy {
        K::class.java.declaredFields.mapNotNull { f ->
            f.isAccessible = true
            f.get(this) as? Key<*>
        }
    }
}

enum class TapAction(val label: String) {
    OPEN("Open app"), EXPAND("Expand"), HIDE("Hide"), CLEAR("Clear notification"), QUICK_APPS("Quick Access Apps")
}

enum class Event(val label: String, val defaultColor: Int) {
    CHARGING("Charging", 0xFF34C759.toInt()),
    FULL("Fully charged", 0xFF34C759.toInt()),
    LOW("Low battery", 0xFFFF3B30.toInt()),
    POWER_SAVE("Power saving", 0xFFFFCC00.toInt()),
    BLUETOOTH("Bluetooth connected", 0xFF0A84FF.toInt()),
    INTERNET("Internet connection", 0xFF64D2FF.toInt()),
    RINGER("Ring / Vibrate / Silent", 0xFFFF9F0A.toInt()),
    AIRPLANE("Airplane mode", 0xFFFF9F0A.toInt()),
}

object Timeouts {
    /** Seconds per slider step. Last step = never. */
    val steps = listOf(1, 2, 3, 4, 5, 6, 8, 10, 15, 20, 30, 45, 60, 90, 120, 180, 300, 600, 1800, -1)
    fun seconds(index: Int) = steps[index.coerceIn(0, steps.lastIndex)]
    fun label(index: Int): String {
        val s = seconds(index)
        return when {
            s < 0 -> "Never"
            s < 60 -> "$s s"
            s % 60 == 0 -> "${s / 60} min"
            else -> "${s / 60} min ${s % 60} s"
        }
    }
}

/** Per-app options, stored under a prefixed key. */
enum class NotifType(val label: String) { GROUPS("Groups"), PERSONS("Persons"), RING("Ring"), VIBRATE("Vibrate"), SILENT("Silent") }

object Prefs {
    private lateinit var sp: SharedPreferences
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _version.value++ }

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.getSharedPreferences("islet", Context.MODE_PRIVATE)
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    @Suppress("UNCHECKED_CAST")
    operator fun <T> get(key: Key<T>): T = when (key) {
        is BoolKey -> sp.getBoolean(key.name, key.default) as T
        is IntKey -> sp.getInt(key.name, key.default) as T
        is StrKey -> (sp.getString(key.name, key.default) ?: key.default) as T
    }

    operator fun <T> set(key: Key<T>, value: T) {
        val e = sp.edit()
        when (key) {
            is BoolKey -> e.putBoolean(key.name, value as Boolean)
            is IntKey -> e.putInt(key.name, (value as Int).coerceIn(key.min, key.max))
            is StrKey -> e.putString(key.name, value as String)
        }
        e.apply()
    }

    fun reset(vararg keys: Key<*>) = sp.edit().apply { keys.forEach { remove(it.name) } }.apply()

    // ---- list helpers ----
    fun list(key: StrKey): List<String> = get(key).split(',').filter { it.isNotBlank() }
    fun setList(key: StrKey, items: Collection<String>) = set(key, items.joinToString(","))
    fun toggleIn(key: StrKey, item: String, on: Boolean) {
        val cur = list(key).toMutableList()
        if (on && item !in cur) cur += item
        if (!on) cur -= item
        setList(key, cur)
    }

    // ---- per-app / per-event ----
    fun appColor(pkg: String): Int? = sp.getInt("color:$pkg", 0).takeIf { it != 0 }
    fun setAppColor(pkg: String, color: Int?) = sp.edit().apply { if (color == null) remove("color:$pkg") else putInt("color:$pkg", color) }.apply()
    fun eventColor(e: Event): Int = sp.getInt("ecolor:${e.name}", e.defaultColor)
    fun setEventColor(e: Event, color: Int) = sp.edit().putInt("ecolor:${e.name}", color).apply()
    fun appAutoExpand(pkg: String) = sp.getBoolean("expand:$pkg", false)
    fun setAppAutoExpand(pkg: String, v: Boolean) = sp.edit().putBoolean("expand:$pkg", v).apply()
    fun appTypes(pkg: String): Set<NotifType> =
        sp.getString("types:$pkg", null)?.split(',')?.mapNotNull { n -> NotifType.entries.find { it.name == n } }?.toSet()
            ?: (NotifType.entries.toSet() - NotifType.SILENT)
    fun setAppTypes(pkg: String, types: Set<NotifType>) = sp.edit().putString("types:$pkg", types.joinToString(",") { it.name }).apply()
    fun resetAppCustomizations() = sp.edit().apply {
        sp.all.keys.filter { it.startsWith("color:") || it.startsWith("expand:") || it.startsWith("types:") }.forEach { remove(it) }
    }.apply()

    // ---- backup ----
    fun exportJson(): String {
        val o = JSONObject()
        sp.all.forEach { (k, v) -> o.put(k, v) }
        return o.toString()
    }

    fun importJson(json: String): Boolean = runCatching {
        val o = JSONObject(json)
        val e = sp.edit().clear()
        o.keys().forEach { k ->
            when (val v = o.get(k)) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putInt(k, v.toInt())
                is String -> e.putString(k, v)
                is JSONArray -> Unit
            }
        }
        e.apply()
    }.isSuccess
}

/** Compose: observe a single setting. */
@Composable
fun <T> Key<T>.collect(): State<T> {
    val v by Prefs.version.collectAsState()
    return remember(this) { derivedStateOf { v; Prefs[this] } }
}

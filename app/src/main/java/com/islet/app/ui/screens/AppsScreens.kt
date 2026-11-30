package com.islet.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.data.K
import com.islet.app.data.NotifType
import com.islet.app.data.Prefs
import com.islet.app.data.collect
import com.islet.app.island.Images
import com.islet.app.island.Images.toBitmapSafe
import com.islet.app.ui.components.ButtonRow
import com.islet.app.ui.components.ColorRow
import com.islet.app.ui.components.Divider
import com.islet.app.ui.components.OneSwitch
import com.islet.app.ui.components.PrefSwitch
import com.islet.app.ui.components.Section
import com.islet.app.ui.components.SwitchRow
import com.islet.app.ui.island.BitmapImage
import com.islet.app.ui.theme.OneUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val pkg: String, val label: String, val icon: Bitmap?)

private var appCache: List<AppInfo>? = null

suspend fun loadApps(ctx: Context): List<AppInfo> = appCache ?: withContext(Dispatchers.IO) {
    val pm = ctx.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(launcher, 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != ctx.packageName }
        .map { AppInfo(it.packageName, pm.getApplicationLabel(it).toString(), runCatching { pm.getApplicationIcon(it).toBitmapSafe(96) }.getOrNull()) }
        .sortedBy { it.label.lowercase() }
        .also { appCache = it }
}

@Composable
private fun rememberApps(): List<AppInfo>? {
    val ctx = LocalContext.current
    return produceState<List<AppInfo>?>(appCache, ctx) { value = loadApps(ctx) }.value
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = OneUi.colors
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(50)).background(c.card).padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, null, tint = c.secondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search", color = c.secondary, fontSize = 17.sp)
            BasicTextField(query, onChange, singleLine = true, textStyle = TextStyle(color = c.label, fontSize = 17.sp), cursorBrush = SolidColor(c.tint), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BitmapImage(app.icon, 40.dp, RoundedCornerShape(13.dp))
        Spacer(Modifier.width(12.dp))
        Text(app.label, color = OneUi.colors.label, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = OneUi.colors.secondary) }

// ------------------------------------------------------------------------------------ allow list

@Composable
fun AppsScreen(back: () -> Unit, go: (Route) -> Unit) {
    val apps = rememberApps()
    val v by Prefs.version.collectAsState()
    var query by remember { mutableStateOf("") }
    val allowed = remember(v) { Prefs.list(K.allowedApps).toSet() }
    Page("Apps", "Back", back) {
        Section(footer = "Tap an app for auto expand, colour and notification types.") {
            PrefSwitch(K.autoAddApps, "Add new apps automatically", "New apps can show the island until you turn them off")
            Divider(false)
            Row {
                Box(Modifier.weight(1f)) { ButtonRow("Select all") { apps?.let { a -> Prefs.setList(K.allowedApps, a.map { it.pkg }) } } }
                Box(Modifier.weight(1f)) { ButtonRow("Select none") { Prefs.setList(K.allowedApps, emptyList()) } }
            }
        }
        SearchField(query) { query = it }
        if (apps == null) Loading() else {
            // Everything shown here counts as "decided", so auto add won't re-enable apps the user turned off
            androidx.compose.runtime.LaunchedEffect(apps) { Prefs.setList(K.seenApps, (Prefs.list(K.seenApps) + apps.map { it.pkg }).distinct()) }
            val list = apps.filter { query.isBlank() || it.label.contains(query, true) }
            Section {
                list.forEachIndexed { i, a ->
                    if (i > 0) Divider()
                    val on = a.pkg in allowed
                    AppRow(a, onClick = { go(Route.AppDetail(a.pkg)) }) {
                        Box(Modifier.clip(RoundedCornerShape(50)).clickable { Prefs.toggleIn(K.allowedApps, a.pkg, !on) }) { OneSwitch(on) }
                    }
                }
                if (list.isEmpty()) Text("No apps", color = OneUi.colors.secondary, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
fun AppDetailScreen(pkg: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val v by Prefs.version.collectAsState()
    val label = remember(pkg) { Images.appLabel(ctx, pkg) }
    val allowed = remember(v) { pkg in Prefs.list(K.allowedApps) }
    val types = remember(v) { Prefs.appTypes(pkg) }
    Page(label, "Apps", back) {
        Section {
            SwitchRow("Show in island", allowed, { Prefs.toggleIn(K.allowedApps, pkg, it) })
            Divider(false)
            SwitchRow("Auto expand", remember(v) { Prefs.appAutoExpand(pkg) }, { Prefs.setAppAutoExpand(pkg, it) }, "Open the large island right away")
        }
        Section("Allowed notification types", "Groups and Persons apply to chat apps. Ring, Vibrate and Silent follow the channel's alert style.") {
            NotifType.entries.forEachIndexed { i, t ->
                if (i > 0) Divider(false)
                SwitchRow(t.label, t in types, { on -> Prefs.setAppTypes(pkg, if (on) types + t else types - t) })
            }
        }
        Section("Colour") {
            ColorRow("App colour", remember(v) { Prefs.appColor(pkg) }, { Prefs.setAppColor(pkg, it) }, onClear = { Prefs.setAppColor(pkg, null) })
        }
    }
}

@Composable
fun AppColorsScreen(back: () -> Unit, go: (Route) -> Unit) {
    val apps = rememberApps()
    val v by Prefs.version.collectAsState()
    var query by remember { mutableStateOf("") }
    Page("App colours", "Appearance", back) {
        SearchField(query) { query = it }
        if (apps == null) Loading() else Section(footer = "Apps without a colour use the Auto colour setting.") {
            apps.filter { query.isBlank() || it.label.contains(query, true) }.forEachIndexed { i, a ->
                if (i > 0) Divider()
                val col = remember(v, a.pkg) { Prefs.appColor(a.pkg) }
                AppRow(a, onClick = { go(Route.AppDetail(a.pkg)) }) {
                    if (col != null) Box(Modifier.size(22.dp).clip(CircleShape).background(Color(col)))
                    Icon(Icons.Default.KeyboardArrowRight, null, tint = OneUi.colors.tertiary)
                }
            }
        }
    }
}

@Composable
fun PauseAppsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val apps = rememberApps()
    val v by Prefs.version.collectAsState()
    var query by remember { mutableStateOf("") }
    val chosen = remember(v) { Prefs.list(K.pauseApps) }
    Page("Pause for apps", "Behavior", back) {
        if (chosen.isNotEmpty()) {
            Section(
                "Home screen icons",
                "Opening an app from its own icon can be quicker than the island can step aside, and the app still warns you. An icon added here pauses the island first, so it never does.",
            ) {
                chosen.forEachIndexed { i, pkg ->
                    if (i > 0) Divider(false)
                    ButtonRow("Add ${Images.appLabel(ctx, pkg)} icon") {
                        val asked = LaunchProtectedActivity.pinShortcut(ctx, pkg)
                        if (!asked) Toast.makeText(ctx, "This launcher doesn't accept shortcuts", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        SearchField(query) { query = it }
        if (apps == null) Loading() else Section {
            apps.filter { query.isBlank() || it.label.contains(query, true) }.forEachIndexed { i, a ->
                if (i > 0) Divider()
                val on = a.pkg in chosen
                AppRow(a, onClick = { Prefs.toggleIn(K.pauseApps, a.pkg, !on) }) {
                    if (on) Icon(Icons.Default.CheckCircle, "Selected", tint = OneUi.colors.tint)
                }
            }
        }
    }
}

@Composable
fun QuickAppsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val apps = rememberApps()
    val v by Prefs.version.collectAsState()
    var query by remember { mutableStateOf("") }
    val chosen = remember(v) { Prefs.list(K.quickAppsList) }
    Page("Quick Access Apps", "Behavior", back) {
        Column(Modifier.padding(horizontal = 32.dp, vertical = 4.dp)) {
            Text("${chosen.size} of 6 selected", color = OneUi.colors.secondary, fontSize = 13.sp)
        }
        SearchField(query) { query = it }
        if (apps == null) Loading() else Section {
            apps.filter { query.isBlank() || it.label.contains(query, true) }.forEachIndexed { i, a ->
                if (i > 0) Divider()
                val on = a.pkg in chosen
                AppRow(a, onClick = {
                    if (!on && chosen.size >= 6) Toast.makeText(ctx, "You can pick up to 6 apps", Toast.LENGTH_SHORT).show()
                    else Prefs.toggleIn(K.quickAppsList, a.pkg, !on)
                }) {
                    if (on) Icon(Icons.Default.CheckCircle, "Selected", tint = OneUi.colors.tint)
                }
            }
        }
    }
}

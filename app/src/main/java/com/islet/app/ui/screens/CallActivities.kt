package com.islet.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islet.app.island.CallItem
import com.islet.app.island.CallState
import com.islet.app.island.IslandController
import com.islet.app.ui.components.Glyphs
import com.islet.app.ui.island.BitmapImage
import com.islet.app.ui.island.IOSGreen
import com.islet.app.ui.island.IOSRed
import com.islet.app.ui.island.RoundButton
import com.islet.app.ui.island.formatClock
import com.islet.app.ui.island.rememberNow
import com.islet.app.ui.theme.OneUi
import com.islet.app.ui.theme.IsletTheme

/** Minimal keypad dialer. Required so Dynamic Islet can hold the default-phone-app role. */
class DialerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initial = intent?.data?.schemeSpecificPart.orEmpty()
        setContent { IsletTheme { Dialer(initial) { placeCall(it) } } }
    }

    private fun placeCall(number: String) {
        if (number.isBlank()) return
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 1)
            return
        }
        runCatching { getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), Bundle()) }
            .onFailure { Toast.makeText(this, "Couldn't place the call", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
private fun Dialer(initial: String, onCall: (String) -> Unit) {
    var number by remember { mutableStateOf(initial) }
    val c = OneUi.colors
    Column(
        Modifier.fillMaxSize().background(c.background).windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom,
    ) {
        Text(number.ifEmpty { " " }, color = c.label, fontSize = 36.sp, fontWeight = FontWeight.Light, maxLines = 1)
        Spacer(Modifier.height(28.dp))
        val keys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (k, letters) ->
                    Box(Modifier.size(78.dp).clip(CircleShape).background(c.fill).clickable { number += k }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(k, color = c.label, fontSize = 32.sp)
                            if (letters.isNotEmpty()) Text(letters, color = c.label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(78.dp))
            Box(Modifier.semantics { contentDescription = "Call" }) { RoundButton(Glyphs.Phone, IOSGreen, size = 78.dp) { onCall(number) } }
            Box(
                Modifier.size(78.dp).clip(CircleShape).clickable(enabled = number.isNotEmpty()) { number = number.dropLast(1) },
                contentAlignment = Alignment.Center,
            ) { if (number.isNotEmpty()) Text("Delete", color = c.secondary, fontSize = 15.sp) }
        }
    }
}

/** Full-screen call UI, used when the island overlay isn't running. */
class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IsletTheme {
                val ui by IslandController.ui.collectAsState()
                val call = ui.items.filterIsInstance<CallItem>().firstOrNull()
                LaunchedEffect(call == null) { if (call == null) finish() }
                if (call != null) InCall(call)
            }
        }
    }
}

@Composable
private fun InCall(call: CallItem) {
    val now = rememberNow(call.state == CallState.ACTIVE)
    Column(
        Modifier.fillMaxSize().background(Color(0xFF1C1C1E)).windowInsetsPadding(WindowInsets.safeDrawing).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        BitmapImage(call.photo, 96.dp)
        Spacer(Modifier.height(16.dp))
        Text(call.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Light)
        Text(
            when (call.state) { CallState.RINGING -> "Incoming call"; CallState.DIALING -> "Calling…"; CallState.HOLDING -> "On hold"; else -> call.connectedAt?.let { formatClock(now - it) } ?: "" },
            color = Color.White.copy(alpha = 0.6f), fontSize = 17.sp,
        )
        Spacer(Modifier.weight(1f))
        if (call.state == CallState.RINGING) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                call.decline?.let { RoundButton(Glyphs.CallEnd, IOSRed, size = 76.dp) { IslandController.fire(it) } }
                call.answer?.let { RoundButton(Glyphs.Phone, IOSGreen, size = 76.dp) { IslandController.fire(it) } }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                call.toggleMute?.let { RoundButton(if (call.muted) Glyphs.MicOff else Glyphs.Mic, if (call.muted) Color.White else Color.White.copy(alpha = 0.18f), if (call.muted) Color.Black else Color.White, 72.dp) { it() } }
                call.toggleSpeaker?.let { RoundButton(Glyphs.Speaker, if (call.speaker) Color.White else Color.White.copy(alpha = 0.18f), if (call.speaker) Color.Black else Color.White, 72.dp) { it() } }
            }
            Spacer(Modifier.height(32.dp))
            call.decline?.let { RoundButton(Glyphs.CallEnd, IOSRed, size = 76.dp) { IslandController.fire(it) } }
        }
        Spacer(Modifier.height(24.dp))
    }
}

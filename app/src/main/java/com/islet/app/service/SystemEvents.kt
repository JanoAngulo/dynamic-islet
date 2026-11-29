package com.islet.app.service

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import com.islet.app.data.Event
import com.islet.app.data.K
import com.islet.app.data.Prefs
import com.islet.app.island.EventItem
import com.islet.app.island.IslandController

/** Watches battery, Bluetooth, connectivity, ringer, airplane and power-saving changes. */
class SystemEvents(private val ctx: Context) {

    private var lastPlugged: Boolean? = null
    private var lastLevel = -1
    private var fullShown = false
    private var lowShown = false
    private var lastRinger: Int? = null
    private var online: Boolean? = null
    private val main = Handler(Looper.getMainLooper())

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> onBattery(i)
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val dev = if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    else @Suppress("DEPRECATION") i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    val name = if (ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)
                        runCatching { dev?.name }.getOrNull() else null
                    emit(Event.BLUETOOTH, "Connected", name ?: "Bluetooth device")
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = i.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
                    if (lastRinger != null && lastRinger != mode) {
                        val label = when (mode) { AudioManager.RINGER_MODE_SILENT -> "Silent"; AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"; else -> "Ring" }
                        emit(Event.RINGER, label, "Sound mode")
                    }
                    lastRinger = mode
                }
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                    val on = Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
                    emit(Event.AIRPLANE, if (on) "On" else "Off", "Airplane mode")
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val on = ctx.getSystemService(PowerManager::class.java).isPowerSaveMode
                    emit(Event.POWER_SAVE, if (on) "On" else "Off", "Power saving")
                }
            }
        }
    }

    private val net = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = main.post { onNet(true) }.let { }
        override fun onLost(network: Network) = main.post {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            onNet(cm.activeNetwork != null)
        }.let { }
    }

    fun start() {
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ctx.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED)
        lastRinger = ctx.getSystemService(AudioManager::class.java).ringerMode
        runCatching { ctx.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(net) }
    }

    fun stop() {
        runCatching { ctx.unregisterReceiver(receiver) }
        runCatching { ctx.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(net) }
    }

    private fun onNet(nowOnline: Boolean) {
        val prev = online
        online = nowOnline
        if (prev == null || prev == nowOnline) return
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val via = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Mobile data"
            else -> "Internet"
        }
        emit(Event.INTERNET, if (nowOnline) "Connected" else "No internet", if (nowOnline) via else "Offline")
    }

    private fun onBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val prevPlugged = lastPlugged
        lastPlugged = plugged
        if (prevPlugged != null && plugged && !prevPlugged) { fullShown = false; emit(Event.CHARGING, "$level%", "Charging", level) }
        if (prevPlugged == true && !plugged) IslandController.remove("event:${Event.CHARGING.name}")
        if (plugged && level >= 100 && !fullShown && lastLevel in 0..99) { fullShown = true; emit(Event.FULL, "100%", "Fully charged", 100) }
        if (!plugged && level <= 15 && !lowShown && lastLevel > 15) { lowShown = true; emit(Event.LOW, "$level%", "Low battery", level) }
        if (level > 20) lowShown = false
        lastLevel = level
    }

    private fun emit(e: Event, title: String, subtitle: String, level: Int? = null) {
        if (e.name !in Prefs.list(K.allowedEvents)) return
        if (IslandController.isSleeping()) return
        IslandController.post(EventItem(e, System.currentTimeMillis(), title, subtitle, level, Prefs.eventColor(e)))
    }
}

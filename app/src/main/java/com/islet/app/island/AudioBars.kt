package com.islet.app.island

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.hypot
import kotlin.math.log10

/** Live FFT bars from the global audio output (session 0). Needs RECORD_AUDIO. */
object AudioBars {
    const val BARS = 6
    private val _bars = MutableStateFlow(FloatArray(BARS))
    val bars: StateFlow<FloatArray> = _bars
    private var viz: Visualizer? = null
    val available: Boolean get() = viz != null

    fun start(ctx: Context) {
        if (viz != null) return
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        viz = runCatching {
            Visualizer(0).apply {
                captureSize = Visualizer.getCaptureSizeRange()[0].coerceAtLeast(128)
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, rate: Int) = Unit
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) {
                        fft ?: return
                        _bars.value = toBars(fft)
                    }
                }, Visualizer.getMaxCaptureRate() / 2, false, true)
                enabled = true
            }
        }.getOrNull()
    }

    fun stop() {
        viz?.runCatching { enabled = false; release() }
        viz = null
        _bars.value = FloatArray(BARS)
    }

    private fun toBars(fft: ByteArray): FloatArray {
        val n = fft.size / 2
        val out = FloatArray(BARS)
        // log-spaced bands across the lower half of the spectrum
        var start = 1
        for (b in 0 until BARS) {
            val end = (n * Math.pow(2.0, (b + 1 - BARS).toDouble() * 1.2)).toInt().coerceIn(start + 1, n)
            var sum = 0.0
            for (k in start until end) sum += hypot(fft[2 * k].toDouble(), fft[2 * k + 1].toDouble())
            val avg = sum / (end - start)
            out[b] = (log10(1 + avg) / 2.2).toFloat().coerceIn(0f, 1f)
            start = end
        }
        return out
    }
}

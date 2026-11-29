package com.islet.app.island

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.util.LruCache
import com.islet.app.data.K
import com.islet.app.data.Prefs

object Images {
    private val iconCache = LruCache<String, Bitmap>(64)
    private val labelCache = HashMap<String, String>()

    fun Drawable.toBitmapSafe(size: Int = 128): Bitmap {
        if (this is BitmapDrawable && bitmap != null) return bitmap
        val w = if (intrinsicWidth > 0) intrinsicWidth.coerceAtMost(size) else size
        val h = if (intrinsicHeight > 0) intrinsicHeight.coerceAtMost(size) else size
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        setBounds(0, 0, w, h)
        draw(c)
        return b
    }

    fun Icon.toBitmap(ctx: Context): Bitmap? = runCatching { loadDrawable(ctx)?.toBitmapSafe() }.getOrNull()

    fun appIcon(ctx: Context, pkg: String): Bitmap? {
        iconCache.get(pkg)?.let { return it }
        return runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmapSafe() }.getOrNull()?.also { iconCache.put(pkg, it) }
    }

    /** Icon of a media session's custom action (like, shuffle…), loaded from the playing app's resources. */
    fun actionIcon(ctx: Context, pkg: String, resId: Int): Bitmap? {
        if (resId == 0) return null
        val key = "action:$pkg:$resId"
        iconCache.get(key)?.let { return it }
        return runCatching { Icon.createWithResource(pkg, resId).loadDrawable(ctx)?.toBitmapSafe(96) }
            .getOrNull()?.also { iconCache.put(key, it) }
    }

    fun appLabel(ctx: Context, pkg: String): String = labelCache.getOrPut(pkg) {
        runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    /** Most vivid colour in the bitmap (cheap: samples a 24x24 grid). */
    fun dominantColor(b: Bitmap?): Int? {
        b ?: return null
        val small = runCatching { Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), 24, 24, true) }.getOrNull() ?: return null
        val hsv = FloatArray(3)
        var best = 0f
        var bestColor: Int? = null
        for (x in 0 until 24) for (y in 0 until 24) {
            val c = small.getPixel(x, y)
            if (Color.alpha(c) < 200) continue
            Color.colorToHSV(c, hsv)
            val score = hsv[1] * hsv[2]
            if (score > best) { best = score; bestColor = c }
        }
        return if (best > 0.2f) bestColor else null
    }

    /** Accent for an app according to the colour settings: custom per-app colour wins, then auto colour. */
    fun accentFor(ctx: Context, pkg: String, icon: Bitmap?): Int? {
        Prefs.appColor(pkg)?.let { return it }
        return when (Prefs[K.autoColor]) {
            2, 3 -> dominantColor(icon ?: appIcon(ctx, pkg))
            4 -> ctx.getColor(android.R.color.system_accent1_500)
            else -> null
        }
    }
}

package com.aether.materialyoutv

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import java.io.File

class App(val label: String, val intent: Intent, val image: ImageBitmap, val colors: List<Color>, val art: Art?)
class Art(val logo: Int, val w: Int, val h: Int, val colors: List<Color>)

private fun hex(v: Long) = Color(v)
private val arts = mapOf(
    "spotify" to Art(R.drawable.spotify, 72, 70, listOf(hex(0xFF1ED760))),
    "youtube" to Art(R.drawable.youtube, 74, 54, listOf(hex(0xFFFFFFFF))),
    "primevideo" to Art(R.drawable.primevideo, 72, 64, listOf(hex(0xFF0677FF))),
    "hulu" to Art(R.drawable.hulu, 78, 32, listOf(hex(0xFF000000))),
    "disney" to Art(R.drawable.disney, 92, 58, listOf(hex(0xFF042D3E), hex(0xFF053447), hex(0xFF0A7F90), hex(0xFF73E2EB))),
    "tubi" to Art(R.drawable.tubi, 92, 38, listOf(hex(0xFF8C00E6), hex(0xFF4400A0))))

/** Stretches the corner colors over the card so a banner has no visible box. */
private fun feather(src: Bitmap): Bitmap {
    val b = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(b)
    val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    val w = b.width.toFloat(); val h = b.height.toFloat()
    for ((x, y) in listOf(w to 0f, 0f to h)) {
        paint.shader = LinearGradient(0f, 0f, x, y, intArrayOf(0, -1, -1, 0), floatArrayOf(0f, .18f, .82f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
    }
    return b
}
class Theme(val container: Color, val content: Color, val wallpaper: ImageBitmap?)

private val favorites = listOf("Spotify", "YouTube", "Prime Video", "Hulu", "Disney+", "Tubi")

fun loadApps(c: Context): List<App> {
    val pm = c.packageManager
    return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != c.packageName }
        .map { info ->
            val a = info.activityInfo
            val banner = a.loadBanner(pm) ?: a.applicationInfo.loadBanner(pm)
            val bmp = banner?.toBitmap(240, 135) ?: info.loadIcon(pm).toBitmap(128, 128)
            val solid = android.graphics.Color.alpha(bmp.getPixel(2, 2)) > 250
            val dark = Palette.from(bmp).generate().getDarkVibrantColor(0xFF333333.toInt())
            // top right first, bottom left last
            val colors = if (solid) listOf(Color(bmp.getPixel(bmp.width - 3, 2)), Color(bmp.getPixel(2, bmp.height - 3)))
                else listOf(Color(dark))
            val intent = Intent(Intent.ACTION_MAIN).setClassName(a.packageName, a.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val label = info.loadLabel(pm).toString()
            val id = label.lowercase().filter { it.isLetter() }
            val art = arts.entries.find { id.startsWith(it.key) }?.value
            App(label, intent, (if (solid) feather(bmp) else bmp).asImageBitmap(), art?.colors ?: colors, art)
        }
        .sortedBy { it.label.lowercase() }
}

fun pickFavorites(apps: List<App>): List<App> {
    fun id(s: String) = s.lowercase().filter { it.isLetter() }
    val named = favorites.mapNotNull { n -> apps.find { id(it.label).startsWith(id(n)) } }
    return (named + apps.filter { it !in named }).take(6)
}

/** Colors come from wallpaper.jpg in the app's external files folder, if there is one. */
fun loadTheme(c: Context): Theme {
    val file = File(c.getExternalFilesDir(null), "wallpaper.jpg")
    val bmp = if (file.exists()) BitmapFactory.decodeFile(file.path)
        else runCatching { c.assets.open("wallpaper.jpg").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    val seed = bmp?.let { Palette.from(it).generate().getVibrantColor(0xFF9A5220.toInt()) }
        ?: 0xFF9A5220.toInt()
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed, hsv)
    fun tone(s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], s, v)))
    return if (bmp == null) Theme(hex(0xFF703813), hex(0xFFFFDCC8), null)
        else Theme(tone(0.83f, 0.44f), tone(0.22f, 1f), bmp.asImageBitmap())
}

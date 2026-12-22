package com.aether.materialyoutv

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import java.io.File

class App(val label: String, val intent: Intent, val image: ImageBitmap, val color: Color)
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
            // Banners fill their corners, so match them. Icons often don't.
            val corner = bmp.getPixel(2, 2)
            val color = if (android.graphics.Color.alpha(corner) > 250) corner
                else Palette.from(bmp).generate().getDarkVibrantColor(0xFF333333.toInt())
            val intent = Intent(Intent.ACTION_MAIN).setClassName(a.packageName, a.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            App(info.loadLabel(pm).toString(), intent, bmp.asImageBitmap(), Color(color))
        }
        .sortedBy { it.label.lowercase() }
}

fun pickFavorites(apps: List<App>): List<App> {
    val named = favorites.mapNotNull { n -> apps.find { it.label.equals(n, true) } }
    return (named + apps.filter { it !in named }).take(6)
}

/** Colors come from wallpaper.jpg in the app's external files folder, if there is one. */
fun loadTheme(c: Context): Theme {
    val file = File(c.getExternalFilesDir(null), "wallpaper.jpg")
    val bmp = if (file.exists()) BitmapFactory.decodeFile(file.path,
        BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }) else null
    val seed = bmp?.let { Palette.from(it).generate().getVibrantColor(0xFF9A5220.toInt()) }
        ?: 0xFF9A5220.toInt()
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed, hsv)
    fun tone(s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], s, v)))
    return Theme(tone(0.85f, 0.44f), tone(0.2f, 1f), bmp?.asImageBitmap())
}

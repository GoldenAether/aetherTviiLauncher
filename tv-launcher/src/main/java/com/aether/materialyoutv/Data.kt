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
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import java.io.File

class App(val label: String, val intent: Intent, val image: ImageBitmap, val colors: List<Color>, val art: Art?, val tinted: Boolean = false, val id: String = "")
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
        paint.shader = LinearGradient(0f, 0f, x, y, intArrayOf(0, -1, -1, 0), floatArrayOf(0f, .04f, .96f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
    }
    return b
}
class Theme(val container: Color, val content: Color, val surface: Color, val accents: List<Color>, val wallpaper: ImageBitmap?)

private val favorites = listOf("Spotify", "YouTube", "Prime Video", "Hulu", "Disney+", "Tubi")

// Installed, but not shown by Amazon's own app list.
private val alwaysHidden = setOf("com.amazon.minitv.android.app",
    "com.amazon.tv.launcher", "com.amazon.firehomestarter", "com.amazon.ftv.profilepicker", "com.amazon.tv.oobe")

fun hidden() = Cfg["hidden", ""].split(",").filter { it.isNotEmpty() }.toSet()

fun loadApps(c: Context): List<App> {
    val pm = c.packageManager
    val pack = Cfg["pack","None"].takeIf { it != "None" }?.let { p -> iconPacks(c)[p]?.let { loadPack(c, it) } }
    val themed = Cfg["icons","Brand"] == "Themed"
    val theme = loadTheme(c)
    return (inputs(c, theme) + listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != c.packageName }
        .map { info ->
            val a = info.activityInfo
            val banner = a.loadBanner(pm) ?: a.applicationInfo.loadBanner(pm)
            val bmp = banner?.toBitmap(480, 270) ?: (runCatching { pm.getResourcesForApplication(a.packageName).getDrawableForDensity(info.iconResource, 640, null) }.getOrNull()
                ?: info.loadIcon(pm)).toBitmap(256, 256)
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
            val custom = pack?.icon(a.packageName, a.name, label)
            val tinted = custom != null && themed
            val image = custom?.let { d ->
                val fg = if (tinted && d is AdaptiveIconDrawable) d.foreground else d
                fg.toBitmap(320, 320)
            } ?: if (solid) feather(bmp) else bmp
            val useArt = art.takeIf { custom == null }
            App(label, intent, image.apply { setHasMipMap(true) }.asImageBitmap(),
                if (themed) listOf(theme.accents[Math.floorMod(a.packageName.hashCode(), 3)]) else useArt?.colors ?: colors, useArt, tinted, a.packageName)
        }
        ).filter { it.id !in alwaysHidden && it.id !in hidden() }.sortedBy { it.label.lowercase() }
}

fun pickFavorites(apps: List<App>): List<App> {
    fun id(s: String) = s.lowercase().filter { it.isLetter() }
    val named = favorites.mapNotNull { n -> apps.find { id(it.label).startsWith(id(n)) } }
    val auto = named + apps.filter { it !in named && !it.id.startsWith("input:") }
    val n = 6
    return (0 until n.coerceAtLeast(6)).mapNotNull { i -> apps.find { it.id == Cfg["slot$i",""] } ?: auto.getOrNull(i) }
}

private fun images(c: Context, own: String, shared: String): List<File> =
    listOf(File(c.getExternalFilesDir(null), own).apply { mkdirs() }, File("/sdcard/Pictures", shared))
        .flatMap { it.listFiles()?.toList() ?: emptyList() }
        .filter { it.extension.lowercase() in listOf("jpg", "jpeg", "png") }.sortedBy { it.name }

fun wallpapers(c: Context) = images(c, "wallpapers", "Wallpapers")
fun avatars(c: Context) = images(c, "avatars", "Avatars")

/** Material-style tonal roles: the wallpaper gives the hue, L* gives the tone. */
fun loadTheme(c: Context): Theme {
    val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inSampleSize = if ((File(Cfg["wall",""]).length()) > 3_000_000) 2 else 1 }
    val name = Cfg["wall","Default"]
    val bmp = if (name == "None") null else File(name).takeIf { it.isFile }
        ?.let { BitmapFactory.decodeFile(it.path, opts) }
        ?: runCatching { c.assets.open("wallpaper.jpg").use { BitmapFactory.decodeStream(it, null, opts) } }.getOrNull()
    val seed = bmp?.let { Palette.from(it).generate().getVibrantColor(0xFF9A5220.toInt()) } ?: 0xFF9A5220.toInt()
    val lab = DoubleArray(3)
    ColorUtils.colorToLAB(seed, lab)
    val base = kotlin.math.atan2(lab[2], lab[1])
    val chroma = when (Cfg["style","Tonal"]) { "Vibrant" -> 64.0; "Neutral" -> 10.0; else -> 42.0 }
    fun tone(l: Double, ch: Double, hue: Double = base) = Color(ColorUtils.LABToColor(l, ch * kotlin.math.cos(hue), ch * kotlin.math.sin(hue)))
    return Theme(tone(35.0, chroma), tone(94.0, 8.0), tone(12.0, 8.0),
        listOf(tone(36.0, chroma), tone(60.0, chroma), tone(48.0, chroma)), bmp?.asImageBitmap())
}

/** HDMI and other wired sources, shown as apps so they can sit in the drawer or dock. */
private fun inputs(c: Context, theme: Theme): List<App> = runCatching {
    c.getSystemService(android.media.tv.TvInputManager::class.java).tvInputList
        .filter { it.isPassthroughInput && it.parentId == null }
        .mapNotNull { input ->
            val label = input.loadLabel(c).toString()
            val bmp = Bitmap.createBitmap(448, 336, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = -1; style = Paint.Style.STROKE; strokeWidth = 18f; strokeJoin = Paint.Join.ROUND
            }
            val port = android.graphics.Path().apply {
                moveTo(104f, 60f); lineTo(344f, 60f); lineTo(344f, 130f); lineTo(296f, 180f)
                lineTo(152f, 180f); lineTo(104f, 130f); close()
            }
            canvas.drawPath(port, paint)
            paint.style = Paint.Style.FILL; paint.textSize = 72f; paint.textAlign = Paint.Align.CENTER
            paint.isFakeBoldText = true
            canvas.drawText(label.take(11), 224f, 290f, paint)
            // Amazon's switch service takes its own port numbers, not the hardware ones.
            val hdmi = Regex("hdmi\\s*(\\d)", RegexOption.IGNORE_CASE).let { it.find(label) ?: it.find(input.id) }
            val type = when (hdmi?.groupValues?.get(1)) {
                "1" -> 2; "2" -> 3; "3" -> 4; "4" -> 10
                else -> if (input.type == android.media.tv.TvInputInfo.TYPE_COMPOSITE) 11 else return@mapNotNull null
            }
            val service = "com.amazon.tv.inputpreference.service"
            val intent = Intent().setClassName(service, "$service.KaminoInputSwitchService")
                .putExtra("tifId", input.id).putExtra("inputType", type)
            App(label, intent, bmp.asImageBitmap(), listOf(theme.container), null, false, "input:${input.id}")
        }.sortedBy { it.label }
}.getOrDefault(emptyList())

fun openApp(c: Context, intent: Intent) {
    runCatching { if (intent.hasExtra("inputType")) c.startService(intent) // Crossfade from the expanded card into the app.
        else c.startActivity(intent, android.app.ActivityOptions
            .makeCustomAnimation(c, android.R.anim.fade_in, android.R.anim.fade_out).toBundle()) }
}

package com.aether.flip

import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class App(val id: String, val name: String, val icon: ImageBitmap?, val color: Color)
enum class Screen { HOME, DRAWER, REMOTE }

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf(Screen.HOME)
    private var apps by mutableStateOf(listOf<App>())
    private var favs by mutableStateOf(listOf<String>())
    private var fav by mutableIntStateOf(0)
    private var sel by mutableIntStateOf(0)
    private var status by mutableStateOf("Ready")
    private var accent by mutableStateOf(Color(0xFF703813))
    private val prefs by lazy { getSharedPreferences("flip", MODE_PRIVATE) }
    private val font = FontFamily(Font(R.font.nunito, FontWeight.Bold))
    private val keypad = listOf(8, 9, 10, 11, 12, 13, 14, 15, 16, KeyEvent.KEYCODE_STAR,
        KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_POUND)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        favs = prefs.getString("favs", "")!!.split(",").filter { it.isNotEmpty() }
        setContent { Ui() }
    }

    override fun onResume() { super.onResume(); load() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); screen = Screen.HOME }

    private fun load() {
        WallpaperManager.getInstance(this).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            ?.let { accent = Color(it.primaryColor.toArgb()) }
        val base = accent.toArgb()
        thread {
            val pm = packageManager
            val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != packageName }
                .distinctBy { it.activityInfo.packageName }
                .map {
                    val bmp = it.loadIcon(pm).toBitmap(72, 72)
                    val p = Palette.from(bmp).generate()
                    // App color, nudged toward the wallpaper, dark enough for white text
                    val mix = ColorUtils.blendARGB(p.getVibrantColor(p.getDominantColor(base)), base, 0.3f)
                    App(it.activityInfo.packageName, it.loadLabel(pm).toString(), bmp.asImageBitmap(),
                        Color(ColorUtils.blendARGB(mix, android.graphics.Color.BLACK, 0.25f)))
                }.sortedBy { it.name.lowercase() }
            runOnUiThread {
                apps = list
                sel = sel.coerceIn(0, maxOf(0, list.size - 1))
                if (favs.isEmpty()) favs = list.take(5).map { it.id }
            }
        }
    }

    private fun dock() = favs.mapNotNull { id -> apps.find { it.id == id } } +
        App("tv", "TV remote", null, accent) + App("all", "All apps", null, accent)

    private fun open(a: App) {
        when (a.id) {
            "tv" -> { screen = Screen.REMOTE; if (prefs.getString("host", "") == "") pair() }
            "all" -> screen = Screen.DRAWER
            else -> packageManager.getLaunchIntentForPackage(a.id)?.let { startActivity(it) }
        }
    }

    private fun send(c: String, v: String = "") {
        val host = prefs.getString("host", "")
        val url = "http://$host:8765/cmd?pin=${prefs.getString("pin", "")}&c=$c&v=${Uri.encode(v)}"
        thread {
            status = runCatching {
                val con = URL(url).openConnection() as HttpURLConnection
                con.connectTimeout = 3000; con.readTimeout = 3000
                when (con.responseCode) { 200 -> "Sent"; 401 -> "Wrong code"; else -> "Turn on the link on your TV" }
            }.getOrDefault("Can't reach the TV")
        }
    }

    private fun field(hint: String, value: String) = EditText(this).apply { this.hint = hint; setText(value) }

    private fun pair() {
        val host = field("TV address", prefs.getString("host", "")!!)
        val pin = field("Six-digit code", prefs.getString("pin", "")!!).apply { inputType = 2 }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(host); addView(pin) }
        AlertDialog.Builder(this).setTitle("Pair with your TV").setView(box).setPositiveButton("Save") { _, _ ->
            prefs.edit().putString("host", host.text.toString().trim()).putString("pin", pin.text.toString().trim()).apply()
        }.show()
    }

    private fun type() {
        val text = field("Type on the TV", "")
        AlertDialog.Builder(this).setView(text).setPositiveButton("Send") { _, _ -> send("text", text.text.toString()) }.show()
    }

    private fun remote(code: Int): Boolean {
        val key = mapOf(19 to "up", 20 to "down", 21 to "left", 22 to "right", 23 to "ok", 66 to "ok",
            4 to "back", 82 to "menu")[code]
        when {
            key != null -> send("key", key)
            code == 8 || code == 25 -> send("volume", "down")
            code == 10 || code == 24 -> send("volume", "up")
            code == 11 -> send("media", "prev")
            code == 12 -> send("media", "toggle")
            code == 13 -> send("media", "next")
            code == KeyEvent.KEYCODE_0 -> send("home")
            code == 14 -> pair()                      // 7
            code == KeyEvent.KEYCODE_POUND -> type()
            code == KeyEvent.KEYCODE_STAR -> screen = Screen.HOME
            else -> return false
        }
        return true
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val code = e.keyCode
        val handled = code in 19..23 || code in keypad || code == 66 || code == 4 || code == 82 ||
            (screen == Screen.REMOTE && code in 24..25)
        if (!handled) return super.dispatchKeyEvent(e)
        if (e.action != KeyEvent.ACTION_DOWN) return true
        val ok = code == 23 || code == 66
        when (screen) {
            Screen.REMOTE -> remote(code)
            Screen.HOME -> {
                val d = dock()
                fav = fav.coerceIn(0, d.size - 1)
                if (code == 21) fav = (fav + d.size - 1) % d.size
                if (code == 22) fav = (fav + 1) % d.size
                if (ok) open(d[fav])
                if (code == 20) screen = Screen.DRAWER
                if (code == 82) open(d[d.size - 2])
            }
            Screen.DRAWER -> if (code == 4) screen = Screen.HOME else if (apps.isNotEmpty()) {
                val step = mapOf(19 to -3, 20 to 3, 21 to -1, 22 to 1)[code]
                if (step != null) sel = (sel + step).coerceIn(0, apps.size - 1)
                if (ok) open(apps[sel])
                val n = keypad.indexOf(code)
                if (n >= 0) apps.getOrNull(sel / 12 * 12 + n)?.let { open(it) }
                if (code == 82) {
                    val id = apps[sel].id
                    favs = if (id in favs) favs - id else favs + id
                    prefs.edit().putString("favs", favs.joinToString(",")).apply()
                }
            }
        }
        return true
    }

    @Composable private fun Label(t: String, size: Int = 12, m: Modifier = Modifier) = BasicText(t, m,
        TextStyle(Color.White, size.sp, fontFamily = font, textAlign = TextAlign.Center,
            shadow = Shadow(Color.Black, blurRadius = 6f)), maxLines = 1, overflow = TextOverflow.Ellipsis)

    @Composable private fun Ui() {
        Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (screen) {
                Screen.HOME -> Home()
                Screen.DRAWER -> Drawer()
                Screen.REMOTE -> Remote()
            }
        }
    }

    @Composable private fun ColumnScope.Home() {
        AndroidView({ TextClock(it).apply { format12Hour = "h:mm"; textSize = 48f; setTextColor(-1)
            typeface = resources.getFont(R.font.nunito); setShadowLayer(8f, 0f, 2f, -16777216) } })
        AndroidView({ TextClock(it).apply { format12Hour = "EEEE, MMMM d"; format24Hour = format12Hour
            textSize = 13f; setTextColor(-1); setShadowLayer(6f, 0f, 1f, -16777216) } })
        Spacer(Modifier.weight(1f))
        val d = dock()
        val at = fav.coerceIn(0, d.size - 1)
        val first = (at - 1).coerceIn(0, maxOf(0, d.size - 3))
        Label(d[at].name, 14)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), Arrangement.spacedBy(5.dp)) {
            d.drop(first).take(3).forEachIndexed { i, a ->
                val on = first + i == at
                val slant = GenericShape { s, _ ->
                    moveTo(s.width * .18f, 0f); lineTo(s.width, 0f); lineTo(s.width * .82f, s.height); lineTo(0f, s.height); close()
                }
                Box(Modifier.weight(1f).height(if (on) 100.dp else 88.dp).clip(slant)
                    .background(if (on) Color.White else a.color).padding(if (on) 3.dp else 0.dp)
                    .clip(slant).background(a.color), Alignment.Center) {
                    if (a.icon != null) Image(a.icon, a.name, Modifier.size(40.dp))
                    else Label(if (a.id == "tv") "TV" else "•••", 18)
                }
            }
        }
    }

    @Composable private fun ColumnScope.Drawer() {
        Label(apps.getOrNull(sel)?.name ?: "Loading", 14)
        apps.drop(sel / 12 * 12).take(12).chunked(3).let { rows ->
            for (r in 0..3) Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0..2) {
                    val a = rows.getOrNull(r)?.getOrNull(c)
                    Box(Modifier.weight(1f).fillMaxHeight().padding(3.dp), Alignment.Center) {
                        if (a != null) {
                            val on = a == apps.getOrNull(sel)
                            val shape = RoundedCornerShape(if (on) 24.dp else 18.dp)
                            Box(Modifier.fillMaxSize().scale(if (on) 1.07f else 1f).clip(shape).background(a.color)
                                .border(if (on) 3.dp else 0.dp, if (on) Color.White else Color.Transparent, shape),
                                Alignment.Center) { a.icon?.let { Image(it, a.name, Modifier.size(38.dp)) } }
                        }
                    }
                }
            }
        }
    }

    @Composable private fun ColumnScope.Remote() {
        Label("TV remote", 20)
        Label(status, 13)
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(accent).padding(14.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            listOf("D-pad and OK: move, select", "1 / 3: volume", "4 5 6: previous, play, next",
                "0: TV home", "#: type text", "7: pair", "✱: close remote").forEach { Label(it) }
        }
    }
}

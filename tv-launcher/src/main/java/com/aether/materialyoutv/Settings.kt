package com.aether.materialyoutv

import android.content.Context
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.activity.compose.BackHandler
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import org.xmlpull.v1.XmlPullParser

object Cfg {
    lateinit var prefs: SharedPreferences
    var rev by mutableIntStateOf(0)
    operator fun get(key: String, default: String) = prefs.getString(key, default) ?: default
    operator fun set(key: String, value: String) { prefs.edit().putString(key, value).apply(); rev++ }
    fun reset() { prefs.edit().clear().apply(); rev++ }
}

fun iconPacks(c: Context): Map<String, String> {
    val pm = c.packageManager
    return listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
        .flatMap { pm.queryIntentActivities(Intent(it), 0) }
        .associate { it.activityInfo.applicationInfo.loadLabel(pm).toString() to it.activityInfo.packageName }
}

class IconPack(private val res: Resources, private val pkg: String, private val map: Map<String, String>) {
    // Fire TV package names often differ from phone ones, so fall back to the app's name.
    fun icon(app: String, activity: String, label: String): Drawable? {
        val clean = label.lowercase().filter { it.isLetterOrDigit() }
        val matched = map["$app/$activity"] ?: map[app] ?: map[clean]
        // Fire TV's Prime Video has its own package and label, so ask Lawnicons for its drawable directly.
        val prime = "amazon_prime_video".takeIf { app == "com.amazon.firebat" || "primevideo" in clean }
        val id = listOfNotNull(matched, prime).map { res.getIdentifier(it, "drawable", pkg) }
            .firstOrNull { it != 0 } ?: return null
        return runCatching { res.getDrawable(id, null) }.getOrNull()
    }
}

fun loadPack(c: Context, pkg: String): IconPack? = runCatching {
    val res = c.packageManager.getResourcesForApplication(pkg)
    val id = res.getIdentifier("appfilter", "xml", pkg)
    val xml: XmlPullParser = if (id != 0) res.getXml(id)
        else android.util.Xml.newPullParser().apply { setInput(res.assets.open("appfilter.xml"), null) }
    val map = HashMap<String, String>()
    while (xml.next() != XmlPullParser.END_DOCUMENT) {
        if (xml.eventType != XmlPullParser.START_TAG || xml.name != "item") continue
        val drawable = xml.getAttributeValue(null, "drawable") ?: continue
        xml.getAttributeValue(null, "component")?.substringAfter('{')?.substringBefore('}')?.let {
            map[it] = drawable
            map.putIfAbsent(it.substringBefore('/'), drawable)
        }
        xml.getAttributeValue(null, "name")?.let { map.putIfAbsent(it.lowercase().filter { ch -> ch.isLetterOrDigit() }, drawable) }
    }
    IconPack(res, pkg, map)
}.getOrNull()

private class Pick(val label: String, val on: Boolean, val preview: @Composable () -> Unit, val set: () -> Unit)
private class Option(val title: String, val value: String, val picks: List<Pick>)

@Composable
private fun Preview(key: String, value: String, theme: Theme) {
    val n = if (value == "Small") 36 else if (value == "Large") 80 else if (value == "Huge") 100 else 56
    when (key) {
        "shape" -> Box(Modifier.size(52.dp, 80.dp).clip(if (value == "Slanted") GenericShape { s, _ ->
            moveTo(s.width * .3f, 0f); lineTo(s.width, 0f); lineTo(s.width * .7f, s.height); lineTo(0f, s.height); close()
        } else RoundedCornerShape(if (value == "Pill") 26.dp else if (value == "Square") 3.dp else 14.dp)).background(theme.accents[1]))
        "size" -> Box(Modifier.size(48.dp, n.dp).clip(RoundedCornerShape(10.dp)).background(theme.accents[1]))
        "iconsize" -> Box(Modifier.size((n * .8f).dp).clip(RoundedCornerShape(50)).background(theme.accents[1]))
        "clock", "dock" -> Box(Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x33FFFFFF))) {
            if (value != "Hidden") Box(Modifier.align(when (value) {
                "Left" -> Alignment.CenterStart; "Right" -> Alignment.CenterEnd; "Bottom" -> Alignment.BottomCenter
                else -> Alignment.Center
            }).padding(if (value == "Raised") 8.dp else 0.dp).size(if (key == "dock") 110.dp else 44.dp, 20.dp).background(theme.accents[1]))
        }
        "style", "icons" -> Row {
            val colors = if (value == "Brand") listOf(Color(0xFF1ED760), Color.White, Color(0xFF0677FF))
                else if (value == "Neutral") listOf(Color.DarkGray, Color.Gray, Color.LightGray) else theme.accents
            colors.forEach { Box(Modifier.size(if (value == "Vibrant") 40.dp else 32.dp).background(it)) }
        }
        "clockbg" -> if (value == "Cookie") Box(Modifier.size(80.dp).drawBehind { cookie(theme.content) }, Alignment.Center) {
            BasicText("12\n30", style = TextStyle(theme.container, 22.sp, lineHeight = 22.sp))
        } else Column(Modifier.clip(RoundedCornerShape(if (value == "Pill") 40.dp else 14.dp))
            .background(if (value == "Off") Color.Transparent else theme.content).padding(16.dp, 6.dp),
            horizontalAlignment = Alignment.End) {
            val ink = if (value == "Off") theme.content else theme.container
            BasicText("December 22", style = TextStyle(ink, 11.sp))
            BasicText("12:30PM", style = TextStyle(ink, 24.sp))
        }
        "wall" -> {
            val c = LocalContext.current
            val image = remember(value) { runCatching {
                val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                when (value) {
                    "None" -> null
                    "Default" -> c.assets.open("wallpaper.jpg").use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
                    else -> android.graphics.BitmapFactory.decodeFile(value, o)
                }?.asImageBitmap()
            }.getOrNull() }
            Box(Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(8.dp)).background(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF5B7095), Color(0xFFD89A55), Color(0xFF2A2018))))) {
                image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        else -> BasicText(if (key == "count") value else "♪", style = TextStyle(theme.content, 44.sp))
    }
}

@Composable
fun SettingsScreen(apps: List<App>, theme: Theme) {
    val c = LocalContext.current
    Cfg.rev
    var open by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableIntStateOf(0) }
    fun option(title: String, key: String, values: List<String>): Option {
        val now = Cfg[key, values[0]]
        return Option(title, now.substringAfterLast('/'), values.map { v ->
            Pick(v.substringAfterLast('/'), v == now, { Preview(key, v, theme) }) { Cfg[key] = v }
        })
    }
    val options = mutableListOf(
        option("Card height", "size", listOf("Medium", "Large", "Small")),
        option("Icon size", "iconsize", listOf("Medium", "Large", "Huge", "Small")),
        option("Clock position", "clock", listOf("Right", "Left", "Center", "Hidden")),
        option("Clock background", "clockbg", listOf("Off", "Card", "Pill", "Cookie")),
        option("Color style", "style", listOf("Tonal", "Vibrant", "Neutral")),
        option("Card colors", "icons", listOf("Brand", "Themed")),
        option("Icon pack", "pack", listOf("None") + iconPacks(c).keys),
        option("Wallpaper", "wall", listOf("Default", "None") + wallpapers(c).map { it.path }),
        option("Background music", "music", listOf("Off") + music(c)))
    options += Option("Tablet link", if (Cfg["link", "Off"] == "On") "${Link.address()}   code ${Link.pin(c)}" else "Off",
        listOf("Off", "On").map { v -> Pick(v, v == Cfg["link", "Off"], {}) { Cfg["link"] = v } })
    pickFavorites(apps).forEachIndexed { i, app ->
        options += Option("Dock slot ${i + 1}", app.label, apps.map { a ->
            Pick(a.label, a.id == app.id, { Image(a.image, null, Modifier.size(112.dp, 72.dp)) }) { Cfg["slot$i"] = a.id }
        })
    }
    if (hidden().isNotEmpty()) options += Option("Hidden apps", "${hidden().size} hidden", hidden().map { id ->
        val label = runCatching { c.packageManager.getApplicationInfo(id, 0).loadLabel(c.packageManager).toString() }.getOrDefault(id.substringAfterLast('/'))
        Pick("Show $label", false, {}) { Cfg["hidden"] = (hidden() - id).joinToString(",") }
    })
    options += Option("System settings", "Network, display, sound", listOf(Pick("Back", false, {}, {}),
        Pick("Open", false, {}) { runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } }))
    options += Option("Reset everything", "", listOf(
        Pick("Keep my setup", false, {}, {}), Pick("Reset", false, {}) { Cfg.reset() }))

    val current = options.find { it.title == open }
    val rows = remember { HashMap<Int, FocusRequester>() }
    val state = rememberLazyListState()
    LaunchedEffect(open) { if (open == null) { withFrameNanos { }; runCatching { rows[last]?.requestFocus() } } }
    if (current != null) {
        BackHandler { open = null }
        val first = remember { FocusRequester() }
        val start = current.picks.indexOfFirst { it.on }.coerceAtLeast(0)
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
        Column(Modifier.fillMaxSize().background(theme.surface).padding(48.dp, 27.dp)) {
            BasicText(current.title, Modifier.padding(bottom = 16.dp), TextStyle(theme.content, 36.sp))
            LazyVerticalGrid(GridCells.Fixed(4), state = rememberLazyGridState(start),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(current.picks.size) { i ->
                    val pick = current.picks[i]
                    var focused by remember { mutableStateOf(false) }
                    Column(Modifier.height(160.dp).then(if (i == start) Modifier.focusRequester(first) else Modifier)
                        .onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(if (focused) 36.dp else 16.dp))
                        .background(if (focused) theme.container else Color(0x1FFFFFFF))
                        .clickable { pick.set(); open = null }.padding(8.dp),
                        Arrangement.Center, Alignment.CenterHorizontally) {
                        pick.preview()
                        BasicText((if (pick.on) "✓ " else "") + pick.label, Modifier.padding(top = 8.dp),
                            TextStyle(theme.content, 17.sp), maxLines = 1)
                    }
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(theme.surface), state, PaddingValues(120.dp, 27.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item { BasicText("Settings", Modifier.padding(8.dp, 16.dp), TextStyle(theme.content, 44.sp)) }
        item { BasicText("To add wallpapers or music, put files in Pictures, Music or Download on this TV.", Modifier.padding(8.dp), TextStyle(theme.content, 16.sp)) }
        items(options.size) { i ->
            var focused by remember { mutableStateOf(false) }
            val o = options[i]
            val ink = if (focused) Color.Black else theme.content
            Row(Modifier.fillMaxWidth().focusRequester(rows.getOrPut(i) { FocusRequester() })
                .onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(if (focused) 32.dp else 8.dp))
                .background(if (focused) theme.content else Color(0x1FFFFFFF))
                .clickable { last = i; open = o.title }.padding(24.dp, 10.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    BasicText(o.title, style = TextStyle(ink, 21.sp))
                    BasicText(o.value, style = TextStyle(ink.copy(alpha = .7f), 16.sp))
                }
                BasicText("›", style = TextStyle(ink, 30.sp))
            }
        }
    }
}

fun music(c: Context): List<String> = listOfNotNull(c.getExternalFilesDir(null), java.io.File("/sdcard/Music"), java.io.File("/sdcard/Download"))
    .flatMap { it.listFiles()?.toList() ?: emptyList() }
    .filter { it.extension.lowercase() in listOf("mp3", "m4a", "ogg", "flac", "wav") }.map { it.path }

/** What the remote's extra buttons act on. */
object Remote {
    var app: App? = null
    var menu by mutableStateOf<App?>(null)
    var jump by mutableIntStateOf(0)
}

@Composable
fun ContextMenu(app: App, theme: Theme) {
    val c = LocalContext.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    fun system(action: String) = runCatching { c.startActivity(Intent(action, android.net.Uri.parse("package:${app.id}"))) }
    val items = listOf<Pair<String, () -> Unit>>(
        "Open" to { openApp(c, app.intent) },
        "Put in last dock spot" to { Cfg["slot5"] = app.id },
        "Hide" to { Cfg["hidden"] = (hidden() + app.id).joinToString(",") },
        "App info" to { system(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS); Unit },
        "Uninstall" to { system(Intent.ACTION_DELETE); Unit })
    Box(Modifier.fillMaxSize().background(Color(0xAA000000)), Alignment.Center) {
        Column(Modifier.width(360.dp).clip(RoundedCornerShape(32.dp)).background(theme.surface).padding(16.dp).focusGroup()) {
            BasicText(app.label, Modifier.padding(12.dp), TextStyle(theme.content, 26.sp))
            items.forEachIndexed { i, (name, act) ->
                var focused by remember { mutableStateOf(false) }
                BasicText(name, Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                    .onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(24.dp))
                    .background(if (focused) theme.content else Color.Transparent)
                    .clickable { Remote.menu = null; act() }.padding(20.dp, 12.dp),
                    TextStyle(if (focused) Color.Black else theme.content, 20.sp))
            }
        }
    }
}

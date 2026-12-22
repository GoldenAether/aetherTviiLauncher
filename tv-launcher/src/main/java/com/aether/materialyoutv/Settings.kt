package com.aether.materialyoutv

import android.content.Context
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
        val name = map["$app/$activity"] ?: map[app] ?: map[clean] ?: return null
        val id = res.getIdentifier(name, "drawable", pkg)
        return if (id == 0) null else runCatching { res.getDrawable(id, null) }.getOrNull()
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

private class Option(val title: String, val value: String, val next: () -> Unit)

private fun cycle(title: String, key: String, values: List<String>): Option {
    val now = Cfg[key, values[0]]
    return Option(title, now) { Cfg[key] = values[(values.indexOf(now) + 1) % values.size] }
}

@Composable
fun SettingsScreen(apps: List<App>, theme: Theme) {
    val c = LocalContext.current
    Cfg.rev
    val options = mutableListOf(
        cycle("Card shape", "shape", listOf("Slanted", "Rounded", "Pill", "Square")),
        cycle("Card height", "size", listOf("Medium", "Large", "Small")),
        cycle("Icon size", "iconsize", listOf("Medium", "Large", "Huge", "Small")),
        cycle("Dock position", "dock", listOf("Bottom", "Raised")),
        cycle("Clock position", "clock", listOf("Right", "Left", "Center", "Hidden")),
        cycle("Clock background", "clockbg", listOf("Off", "Card", "Pill", "Cookie")),
        cycle("Color style", "style", listOf("Tonal", "Vibrant", "Neutral")),
        cycle("Card colors", "icons", listOf("Brand", "Themed")),
        cycle("Icon pack", "pack", listOf("None") + iconPacks(c).keys),
        cycle("Wallpaper", "wall", listOf("Default", "None") + wallpapers(c).map { it.path }),
        cycle("Background music", "music", listOf("Off") + music(c)),
        cycle("Dock apps", "count", listOf("6", "7", "8", "9", "10")))
    val favs = pickFavorites(apps)
    favs.forEachIndexed { i, app ->
        options += Option("Dock slot ${i + 1}", app.label) {
            Cfg["slot$i"] = apps[(apps.indexOfFirst { it.id == app.id } + 1) % apps.size].id
        }
    }
    options += Option("Reset everything", "") { Cfg.reset() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    LazyColumn(Modifier.fillMaxSize().background(theme.surface), contentPadding = PaddingValues(120.dp, 27.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item { BasicText("Settings", Modifier.padding(8.dp, 16.dp), TextStyle(theme.content, 44.sp)) }
        item { BasicText("Add wallpapers or music: put files in Pictures, Music or Download on this TV, then pick them below.",
            Modifier.padding(8.dp, 0.dp, 8.dp, 12.dp), TextStyle(theme.content, 16.sp)) }
        items(options.size) { i ->
            var focused by remember { mutableStateOf(false) }
            val o = options[i]
            val ink = if (focused) Color.Black else theme.content
            val dots = listOf(0xFFAAB4FF, 0xFFFF9EDB, 0xFFFFB494, 0xFF8FE3A0, 0xFFFFD75E)
            Row(Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                .onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(if (focused) 32.dp else 8.dp))
                .background(if (focused) theme.content else Color(0x1FFFFFFF))
                .clickable(onClick = o.next).padding(18.dp, 10.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(Color(dots[i % 5])), Alignment.Center) {
                    BasicText(o.title.take(1), style = TextStyle(Color.Black, 20.sp))
                }
                Column(Modifier.padding(start = 16.dp)) {
                    BasicText(o.title, style = TextStyle(ink, 21.sp))
                    BasicText(o.value.substringAfterLast('/'), style = TextStyle(ink.copy(alpha = .7f), 16.sp))
                }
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
        "Open" to { runCatching { c.startActivity(app.intent) }; Unit },
        "Add to dock" to {
            val n = Cfg["count", "6"].toInt()
            if (n < 10) { Cfg["slot$n"] = app.id; Cfg["count"] = "${n + 1}" } else Cfg["slot9"] = app.id
        },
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

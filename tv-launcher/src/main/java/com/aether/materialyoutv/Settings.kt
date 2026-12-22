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
        cycle("Card size", "size", listOf("Medium", "Large", "Small")),
        cycle("Dock position", "dock", listOf("Bottom", "Raised")),
        cycle("Clock position", "clock", listOf("Right", "Left", "Center", "Hidden")),
        cycle("Color style", "style", listOf("Tonal", "Vibrant", "Neutral")),
        cycle("Card colors", "icons", listOf("Brand", "Themed")),
        cycle("Icon pack", "pack", listOf("None") + iconPacks(c).keys),
        cycle("Wallpaper", "wall", listOf("Default", "None") + wallpapers(c).map { it.name }),
        cycle("Dock apps", "count", listOf("6", "7", "8", "9", "10", "3", "4", "5")))
    val favs = pickFavorites(apps)
    favs.forEachIndexed { i, app ->
        options += Option("Dock slot ${i + 1}", app.label) {
            Cfg["slot$i"] = apps[(apps.indexOfFirst { it.id == app.id } + 1) % apps.size].id
        }
    }
    options += Option("Reset everything", "") { Cfg.reset() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    LazyColumn(Modifier.fillMaxSize().background(theme.container), contentPadding = PaddingValues(48.dp, 27.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options.size) { i ->
            var focused by remember { mutableStateOf(false) }
            val ink = if (focused) theme.container else theme.content
            Row(Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                .onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(if (focused) 28.dp else 14.dp))
                .background(if (focused) theme.content else Color(0x22FFFFFF))
                .clickable(onClick = options[i].next).padding(24.dp, 14.dp), Arrangement.SpaceBetween) {
                BasicText(options[i].title, style = TextStyle(ink, 24.sp))
                BasicText(options[i].value, style = TextStyle(ink, 24.sp))
            }
        }
    }
}

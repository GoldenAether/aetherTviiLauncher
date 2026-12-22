package com.aether.companion

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val c = LocalContext.current
            MaterialTheme(if (isSystemInDarkTheme()) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c)) {
                Surface(Modifier.fillMaxSize()) { Companion() }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Companion() {
        val prefs = remember { getSharedPreferences("tv", MODE_PRIVATE) }
        var host by remember { mutableStateOf(prefs.getString("host", "")!!) }
        var pin by remember { mutableStateOf(prefs.getString("pin", "")!!) }
        var status by remember { mutableStateOf("Turn on Tablet link in the TV's settings") }
        var state by remember { mutableStateOf<JSONObject?>(null) }
        var text by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("wall") }
        val scope = rememberCoroutineScope()

        fun request(path: String, query: Map<String, String> = emptyMap(), body: Uri? = null) = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val url = Uri.parse("http://${host.trim()}:8765/$path").buildUpon().appendQueryParameter("pin", pin.trim())
                    query.forEach { (k, v) -> url.appendQueryParameter(k, v) }
                    val con = URL(url.toString()).openConnection() as HttpURLConnection
                    con.connectTimeout = 4000; con.readTimeout = 15000
                    if (body != null) {
                        val bytes = contentResolver.openInputStream(body)!!.use { it.readBytes() }
                        con.doOutput = true; con.setFixedLengthStreamingMode(bytes.size)
                        con.outputStream.use { it.write(bytes) }
                    }
                    check(con.responseCode == 200) { if (con.responseCode == 401) "Wrong code" else "TV refused" }
                    con.inputStream.use { it.readBytes().decodeToString() }
                }
            }
            result.onSuccess { if (path == "state") state = JSONObject(it); status = "Connected" }
                .onFailure { status = it.message ?: "Can't reach the TV" }
        }
        fun cmd(name: String, v: String = "", k: String = "") = request("cmd", mapOf("c" to name, "v" to v, "k" to k))

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                val name = contentResolver.query(uri, null, null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
                } ?: "file.jpg"
                status = "Sending $name…"
                request("file", mapOf("v" to name, "as" to target), uri)
            }
        }
        LaunchedEffect(Unit) { while (true) { if (host.isNotBlank() && pin.length == 6) request("state"); delay(4000) } }

        @Composable fun Section(title: String, content: @Composable ColumnScope.() -> Unit) =
            ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge); content()
                }
            }
        @Composable fun Press(label: String, onClick: () -> Unit) =
            FilledTonalButton(onClick, Modifier.height(56.dp)) { Text(label) }

        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Section("TV") {
                OutlinedTextField(host, { host = it; prefs.edit().putString("host", it).apply() }, label = { Text("TV address") }, singleLine = true)
                OutlinedTextField(pin, { pin = it; prefs.edit().putString("pin", it).apply() }, label = { Text("Code") }, singleLine = true)
                Text(status)
            }
            Section(state?.optString("title")?.ifEmpty { null } ?: "Nothing playing") {
                Text(state?.optString("artist") ?: "")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("⏮" to "prev", "⏯" to "toggle", "⏭" to "next").forEach { (l, v) -> Press(l) { cmd("media", v) } }
                    Press("Vol −") { cmd("volume", "down") }; Press("Vol +") { cmd("volume", "up") }
                }
            }
            Section("Remote") {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    Press("▲") { cmd("key", "up") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Press("◀") { cmd("key", "left") }; Press("OK") { cmd("key", "ok") }; Press("▶") { cmd("key", "right") }
                    }
                    Press("▼") { cmd("key", "down") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Press("Back") { cmd("key", "back") }; Press("Home") { cmd("home") }; Press("Menu") { cmd("key", "menu") }
                    }
                }
                OutlinedTextField(text, { text = it }, label = { Text("Type on the TV") }, singleLine = true)
                Press("Send text") { cmd("text", text); text = "" }
            }
            Section("Send to TV") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Press("Wallpaper") { target = "wall"; picker.launch("image/*") }
                    Press("Profile picture") { target = "photo"; picker.launch("image/*") }
                    Press("Music") { target = "music"; picker.launch("audio/*") }
                }
            }
            state?.optJSONObject("settings")?.let { all ->
                Section("Launcher look") {
                    all.keys().forEach { key ->
                        val o = all.getJSONObject(key)
                        Text(mapOf("shape" to "Card shape", "icons" to "Card colors", "style" to "Color style", "clock" to "Clock",
                            "clockbg" to "Clock background", "size" to "Card height", "iconsize" to "Icon size")[key] ?: key)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            o.getString("all").split(",").forEach { v ->
                                FilterChip(o.getString("now") == v, { cmd("set", v, key) }, { Text(v) })
                            }
                        }
                    }
                }
            }
            state?.optJSONArray("apps")?.let { apps ->
                Section("Open on TV") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 0 until apps.length()) apps.getJSONObject(i).let { a ->
                            AssistChip({ cmd("open", a.getString("id")) }, { Text(a.getString("label")) })
                        }
                    }
                }
            }
        }
    }
}

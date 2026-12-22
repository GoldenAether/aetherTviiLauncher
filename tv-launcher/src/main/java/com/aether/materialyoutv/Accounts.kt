package com.aether.materialyoutv

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Each account keeps its own launcher settings. Only the name and picture are saved, no tokens. */
object Accounts {
    private lateinit var app: Context
    private val store get() = app.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    fun init(c: Context) { app = c; use(current) }
    val current get() = store.getString("current", "guest")!!
    val ids get() = listOf("guest") + store.all.keys.filter { it.startsWith("name_") }.map { it.removePrefix("name_") }
    fun nameOf(id: String) = store.getString(if (id == "guest") "guestname" else "name_$id", "Aether")!!
    fun rename(n: String) { store.edit().putString(if (current == "guest") "guestname" else "name_$current", n).apply() }
    val name get() = nameOf(current)
    fun photo() = File(app.filesDir, "$current.jpg").takeIf { it.exists() }
        ?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }

    fun use(id: String) {
        store.edit().putString("current", id).apply()
        Cfg.prefs = app.getSharedPreferences(if (id == "guest") "cfg" else "cfg_$id", Context.MODE_PRIVATE)
        Cfg.rev++
    }

    fun remove(id: String) {
        store.edit().remove("name_$id").apply()
        File(app.filesDir, "$id.jpg").delete()
        use("guest")
    }

    private fun post(url: String, vararg form: Pair<String, String>): JSONObject {
        val con = URL(url).openConnection() as HttpURLConnection
        con.doOutput = true
        con.outputStream.use { out ->
            out.write(form.joinToString("&") { it.first + "=" + java.net.URLEncoder.encode(it.second, "UTF-8") }.toByteArray())
        }
        val stream = if (con.responseCode < 400) con.inputStream else con.errorStream
        return JSONObject(stream.bufferedReader().use { it.readText() })
    }

    /** Google's sign-in flow for TVs: show a code, then wait for approval on a phone. */
    suspend fun signIn(show: (String) -> Unit) = withContext(Dispatchers.IO) {
        val id = BuildConfig.GOOGLE_CLIENT_ID
        val d = post("https://oauth2.googleapis.com/device/code", "client_id" to id, "scope" to "openid email profile")
        val code = d.getString("user_code")
        show("On your phone, open\n${d.getString("verification_url")}\nand enter  $code")
        var wait = d.optLong("interval", 5)
        val end = System.currentTimeMillis() + d.getLong("expires_in") * 1000
        while (System.currentTimeMillis() < end) {
            delay(wait * 1000)
            val t = post("https://oauth2.googleapis.com/token", "client_id" to id,
                "client_secret" to BuildConfig.GOOGLE_CLIENT_SECRET, "device_code" to d.getString("device_code"),
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code")
            if (t.has("id_token")) {
                val body = android.util.Base64.decode(t.getString("id_token").split(".")[1], android.util.Base64.URL_SAFE)
                val user = JSONObject(String(body))
                val sub = user.getString("sub")
                runCatching { URL(user.getString("picture")).openStream().use { i -> File(app.filesDir, "$sub.jpg").outputStream().use { i.copyTo(it) } } }
                store.edit().putString("name_$sub", user.optString("given_name", user.optString("name", "Google user"))).apply()
                return@withContext sub
            }
            when (t.optString("error")) {
                "authorization_pending" -> {}
                "slow_down" -> wait += 5
                else -> error(t.optString("error", "Sign-in failed"))
            }
        }
        error("The code expired")
    }
}

@Composable
fun AccountsScreen(theme: Theme, done: () -> Unit) {
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val first = remember { FocusRequester() }
    Cfg.rev
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }

    @Composable
    fun Choice(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        var focused by remember { mutableStateOf(false) }
        BasicText(label, modifier.width(480.dp).onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(if (focused) 32.dp else 14.dp))
            .background(if (focused) theme.content else Color(0x22FFFFFF))
            .clickable(onClick = onClick).padding(24.dp, 12.dp),
            TextStyle(if (focused) Color.Black else theme.content, 22.sp))
    }

    Column(Modifier.fillMaxSize().background(theme.surface).verticalScroll(rememberScrollState()).padding(48.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        BasicText("Who's watching?", style = TextStyle(theme.content, 40.sp))
        Accounts.ids.forEachIndexed { i, id ->
            Choice(Accounts.nameOf(id) + if (id == Accounts.current) "  ✓" else "",
                if (i == 0) Modifier.focusRequester(first) else Modifier) { job?.cancel(); Accounts.use(id); done() }
        }
        Choice("Add Google account") {
            job?.cancel()
            if (BuildConfig.GOOGLE_CLIENT_ID.isEmpty()) message = "This build has no Google client ID yet."
            else if (BuildConfig.GOOGLE_CLIENT_SECRET.isEmpty()) message = "This build has no Google client secret yet."
            else job = scope.launch {
                message = "Contacting Google…"
                runCatching { Accounts.signIn { message = it } }
                    .onSuccess { Accounts.use(it); done() }
                    .onFailure { if (it is CancellationException) throw it; message = "Couldn't sign in: ${it.message}" }
            }
        }
        if (Accounts.current != "guest") Choice("Remove ${Accounts.name}") { Accounts.remove(Accounts.current) }
        BasicText(message, style = TextStyle(theme.content, 24.sp))
    }
}

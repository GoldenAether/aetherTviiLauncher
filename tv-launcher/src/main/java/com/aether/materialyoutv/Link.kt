package com.aether.materialyoutv

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Lets the tablet type into whatever text box has focus, once selected as the TV's keyboard. */
class LinkKeyboard : InputMethodService() {
    override fun onCreate() { super.onCreate(); current = this }
    override fun onDestroy() { current = null; super.onDestroy() }
    companion object { var current: LinkKeyboard? = null }
}

/** A small server on the home network. Every request needs the code shown in Settings. */
object Link {
    @Volatile var screen: MainActivity? = null
    private var started = false
    private val keys = mapOf("up" to KeyEvent.KEYCODE_DPAD_UP, "down" to KeyEvent.KEYCODE_DPAD_DOWN,
        "left" to KeyEvent.KEYCODE_DPAD_LEFT, "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "ok" to KeyEvent.KEYCODE_DPAD_CENTER, "back" to KeyEvent.KEYCODE_BACK, "menu" to KeyEvent.KEYCODE_MENU)
    private val settings = mapOf("icons" to "Brand,Themed",
        "style" to "Tonal,Vibrant,Neutral", "clock" to "Right,Left,Center,Hidden", "clockbg" to "Off,Card,Pill,Cookie",
        "size" to "Medium,Large,Small", "iconsize" to "Medium,Large,Huge,Small")

    fun pin(c: Context): String {
        val p = c.getSharedPreferences("link", Context.MODE_PRIVATE)
        return p.getString("pin", null) ?: (100000 + java.security.SecureRandom().nextInt(900000)).toString()
            .also { p.edit().putString("pin", it).apply() }
    }

    fun address() = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
        .firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }?.hostAddress ?: "no network"

    @Synchronized fun start(c: Context) {
        if (started) return
        started = true
        thread(isDaemon = true) {
            runCatching {
                ServerSocket(8765).use { server ->
                    while (true) runCatching { server.accept().use { serve(c, it) } }
                }
            }
        }
    }

    private fun serve(c: Context, socket: Socket) {
        socket.soTimeout = 8000
        val input = socket.getInputStream().buffered()
        fun line(): String {
            val s = StringBuilder()
            while (s.length < 4000) { val b = input.read(); if (b < 0 || b == 10) break; if (b != 13) s.append(b.toChar()) }
            return s.toString()
        }
        val uri = Uri.parse(line().split(" ").getOrElse(1) { "/" })
        var length = 0
        while (true) {
            val h = line(); if (h.isEmpty()) break
            if (h.startsWith("content-length:", true)) length = h.substringAfter(':').trim().toInt()
        }
        fun send(code: Int, type: String, bytes: ByteArray) {
            socket.getOutputStream().apply {
                write("HTTP/1.1 $code OK\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(bytes); flush()
            }
        }
        fun reply(code: Int, body: String) = send(code, "text/plain; charset=utf-8", body.toByteArray())
        if (Cfg["link", "Off"] != "On") return reply(403, "off")
        // The page and font hold nothing private, so they load before the code is typed.
        if (uri.path == "/") return send(200, "text/html; charset=utf-8", c.assets.open("remote.html").use { it.readBytes() })
        if (uri.path == "/font") return send(200, "font/ttf", c.resources.openRawResource(R.font.nunito).use { it.readBytes() })
        if (uri.getQueryParameter("pin") != pin(c)) { Thread.sleep(1000); return reply(401, "code") }
        val value = uri.getQueryParameter("v") ?: ""
        when (uri.path) {
            "/icon" -> {
                val pm = c.packageManager
                val d = runCatching { pm.getApplicationBanner(value) ?: pm.getApplicationIcon(value) }.getOrNull() ?: return reply(404, "no")
                val wide = d.intrinsicWidth > d.intrinsicHeight
                val out = java.io.ByteArrayOutputStream()
                d.toBitmap(if (wide) 320 else 192, if (wide) 180 else 192).compress(Bitmap.CompressFormat.PNG, 100, out)
                send(200, "image/png", out.toByteArray())
            }
            "/wall" -> {
                val own = File(Cfg["wall", ""]).takeIf { it.isFile }
                val bytes = own?.readBytes() ?: runCatching { c.assets.open("wallpaper.jpg").use { it.readBytes() } }.getOrNull()
                if (bytes == null || Cfg["wall", ""] == "None") reply(404, "no") else send(200, "image/jpeg", bytes)
            }
            "/state" -> reply(200, state(c))
            "/file" -> {
                val name = File(value).name
                val ext = name.substringAfterLast('.').lowercase()
                if (ext !in listOf("jpg", "jpeg", "png", "mp3", "m4a", "ogg", "flac", "wav") || length !in 1..50_000_000)
                    return reply(400, "file")
                val folder = when (uri.getQueryParameter("as")) { "wall" -> "wallpapers"; "photo" -> "avatars"; else -> "" }
                val file = File(File(c.getExternalFilesDir(null), folder).apply { mkdirs() }, name)
                file.outputStream().use { out ->
                    val buffer = ByteArray(65536); var left = length
                    while (left > 0) { val n = input.read(buffer, 0, minOf(left, buffer.size)); check(n > 0); out.write(buffer, 0, n); left -= n }
                }
                Handler(Looper.getMainLooper()).post {
                    when (uri.getQueryParameter("as")) {
                        "wall" -> Cfg["wall"] = file.path
                        "music" -> Cfg["music"] = file.path
                        "photo" -> Accounts.setPicture(file.path)
                    }
                }
                reply(200, "ok")
            }
            "/cmd" -> {
                Handler(Looper.getMainLooper()).post { runCatching { command(c, uri.getQueryParameter("c") ?: "", value, uri.getQueryParameter("k")) } }
                reply(200, "ok")
            }
            else -> reply(404, "no")
        }
    }

    private fun sessions(c: Context) = runCatching {
        c.getSystemService(MediaSessionManager::class.java)
            .getActiveSessions(android.content.ComponentName(c, MediaListener::class.java))
    }.getOrDefault(emptyList())

    private var cached: Pair<Int, JSONArray>? = null
    private fun colors(c: Context): JSONArray {
        cached?.takeIf { it.first == Cfg.rev }?.let { return it.second }
        val t = loadTheme(c)
        val list = JSONArray()
        (listOf(t.container, t.content, t.surface) + t.accents).forEach { list.put(String.format("#%06X", it.toArgb() and 0xFFFFFF)) }
        cached = Cfg.rev to list
        return list
    }

    private fun state(c: Context): String {
        val m = sessions(c).firstOrNull()?.metadata
        val pm = c.packageManager
        val apps = JSONArray()
        listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in hidden() && it.activityInfo.packageName != c.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
            .forEach { apps.put(JSONObject().put("id", it.activityInfo.packageName).put("label", it.loadLabel(pm).toString())) }
        val set = JSONObject()
        settings.forEach { (k, v) -> set.put(k, JSONObject().put("now", Cfg[k, v.substringBefore(',')]).put("all", v)) }
        return JSONObject().put("title", m?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: "")
            .put("artist", m?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: "")
            .put("apps", apps).put("settings", set).put("name", Accounts.name).put("wall", Cfg["wall", ""])
            .put("colors", colors(c)).toString()
    }

    private fun command(c: Context, name: String, v: String, k: String?) {
        val audio = c.getSystemService(AudioManager::class.java)
        when (name) {
            "key" -> keys[v]?.let { code ->
                val keyboard = LinkKeyboard.current?.takeIf { it.currentInputStarted }
                if (screen != null) {
                    screen?.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                    screen?.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                } else keyboard?.sendDownUpKeyEvents(code)
            }
            "home" -> c.startActivity(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "text" -> LinkKeyboard.current?.currentInputConnection?.commitText(v, 1)
            "open" -> (c.packageManager.getLeanbackLaunchIntentForPackage(v) ?: c.packageManager.getLaunchIntentForPackage(v))?.let { openApp(c, it) }
            "volume" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                if (v == "up") AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "media" -> sessions(c).firstOrNull()?.let {
                val t = it.transportControls
                if (v == "next") t.skipToNext() else if (v == "prev") t.skipToPrevious()
                else if (it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) t.pause() else t.play()
            }
            "set" -> if (k != null && settings[k]?.split(",")?.contains(v) == true) Cfg[k] = v
        }
    }
}

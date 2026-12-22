package com.aether.materialyoutv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Screen { Home, Apps, Accounts, Settings, Player }

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf(Screen.Home)
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Accounts.init(applicationContext)
        Link.start(applicationContext)
        if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != 0)
            requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE), 1)
        setContent {
            // Reload on resume so installs and a new wallpaper show up.
            val data by produceState<Pair<List<App>, Theme>?>(null, resumes, Cfg.rev) {
                playMusicIfChanged()
                value = withContext(Dispatchers.IO) { loadApps(this@MainActivity) to loadTheme(this@MainActivity) }
            }
            BackHandler { if (Remote.menu != null) Remote.menu = null else screen = Screen.Home }
            data?.let { (apps, theme) ->
                Launcher(apps, theme, screen, { screen = it }) { openApp(this@MainActivity, it.intent) }
                Remote.menu?.let { ContextMenu(it, theme) }
            }
        }
    }

    private var playing = "Off"
    private fun playMusicIfChanged() { if (Cfg["music", "Off"] != playing) { playing = Cfg["music", "Off"]; playMusic() } }
    private var player: android.media.MediaPlayer? = null

    override fun onResume() {
        super.onResume(); resumes++; Link.screen = this
        playMusic()
    }

    override fun onPause() { Link.screen = null; player?.release(); player = null; super.onPause() }

    private fun playMusic() {
        player?.release(); player = null
        val path = Cfg["music", "Off"]
        // Stay quiet if another app is already playing.
        if (path != "Off" && !getSystemService(android.media.AudioManager::class.java).isMusicActive) player = runCatching {
            android.media.MediaPlayer().apply { setDataSource(path); isLooping = true; prepare(); start() }
        }.getOrNull()
    }

    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
        val action: () -> Unit = when (e.keyCode) {
            android.view.KeyEvent.KEYCODE_CHANNEL_UP, android.view.KeyEvent.KEYCODE_PAGE_UP -> ({ screen = Screen.Apps })
            android.view.KeyEvent.KEYCODE_CHANNEL_DOWN, android.view.KeyEvent.KEYCODE_PAGE_DOWN -> ({ screen = Screen.Home })
            android.view.KeyEvent.KEYCODE_MENU -> ({ if (screen == Screen.Home || screen == Screen.Apps) Remote.menu = Remote.app })
            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> ({ Remote.jump = -1 })
            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> ({ Remote.jump = 1 })
            else -> return super.dispatchKeyEvent(e)
        }
        if (e.action == android.view.KeyEvent.ACTION_DOWN && e.repeatCount == 0) action()
        return true
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); screen = Screen.Home }
}

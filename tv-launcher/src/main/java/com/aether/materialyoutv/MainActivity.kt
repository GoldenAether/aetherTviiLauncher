package com.aether.materialyoutv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class Screen { Home, Apps, Accounts, Settings }

class MainActivity : ComponentActivity() {
    private var screen by mutableStateOf(Screen.Home)
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Cfg.prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        setContent {
            // Reload on resume so installs and a new wallpaper show up.
            val data by produceState<Pair<List<App>, Theme>?>(null, resumes, Cfg.rev) {
                value = withContext(Dispatchers.IO) { loadApps(this@MainActivity) to loadTheme(this@MainActivity) }
            }
            BackHandler { screen = Screen.Home }
            data?.let { (apps, theme) ->
                Launcher(apps, theme, screen, { screen = it }) { runCatching { startActivity(it.intent) } }
            }
        }
    }

    override fun onResume() { super.onResume(); resumes++ }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); screen = Screen.Home }
}

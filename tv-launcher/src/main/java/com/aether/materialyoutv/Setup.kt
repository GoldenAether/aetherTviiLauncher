package com.aether.materialyoutv

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*

@Composable
private fun Tile(theme: Theme, modifier: Modifier, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(modifier.onFocusChanged { focused = it.isFocused }
        .clip(RoundedCornerShape(if (focused) 40.dp else 20.dp))
        .background(if (focused) theme.content else Color(0x22FFFFFF))
        .clickable(onClick = onClick).padding(20.dp), Alignment.Center) {
        content(if (focused) Color.Black else theme.content)
    }
}

@Composable
fun SetupScreen(apps: List<App>, theme: Theme) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(Accounts.name) }
    val first = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(step) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Column(Modifier.fillMaxSize().background(theme.surface).padding(48.dp),
        Arrangement.Center, Alignment.CenterHorizontally) {
        BasicText(if (step == 0) "Hi! What's your name?" else "Pick your favorite apps", style = TextStyle(theme.content, 40.sp))
        Spacer(Modifier.height(32.dp))
        if (step == 0) {
            var typing by remember { mutableStateOf(false) }
            BasicTextField(name, { name = it.take(20) },
                Modifier.width(420.dp).focusRequester(first).onFocusChanged { typing = it.isFocused }
                    .onPreviewKeyEvent {
                        if (it.key != Key.DirectionDown) false
                        else { if (it.type == KeyEventType.KeyDown) focus.moveFocus(FocusDirection.Down); true }
                    }
                    .border(if (typing) 3.dp else 1.dp, theme.content, RoundedCornerShape(28.dp)).padding(24.dp, 16.dp),
                textStyle = TextStyle(theme.content, 26.sp), singleLine = true, cursorBrush = SolidColor(theme.content),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { step = 1 }))
            Spacer(Modifier.height(24.dp))
            Tile(theme, Modifier.width(220.dp), { step = 1 }) { BasicText("Next", style = TextStyle(it, 24.sp)) }
        } else {
            val need = minOf(6, apps.size)
            var chosen by remember { mutableStateOf(listOf<String>()) }
            BasicText("${chosen.size} of $need picked", style = TextStyle(theme.content, 20.sp))
            LazyVerticalGrid(GridCells.Fixed(5), Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(apps.size) { i ->
                    val app = apps[i]
                    val n = chosen.indexOf(app.id)
                    Tile(theme, Modifier.height(130.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier), {
                        chosen = if (n >= 0) chosen - app.id else chosen + app.id
                        if (chosen.size == need) {
                            Accounts.rename(name.trim().ifEmpty { "Aether" })
                            chosen.forEachIndexed { slot, id -> Cfg["slot$slot"] = id }
                            Cfg["count"] = "6"
                            Cfg["setup"] = "done"
                        }
                    }) { ink ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(app.image, null, Modifier.size(96.dp, 54.dp))
                            BasicText((if (n >= 0) "${n + 1}. " else "") + app.label, style = TextStyle(ink, 15.sp), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

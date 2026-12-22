package com.aether.materialyoutv

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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

private class Preset(val name: String, val about: String, val corner: Int, val values: Map<String, String>)

private fun preset(name: String, about: String, corner: Int, shape: String, icons: String, style: String,
                   clock: String, clockbg: String) = Preset(name, about, corner,
    mapOf("shape" to shape, "icons" to icons, "style" to style, "clock" to clock, "clockbg" to clockbg))

private val presets = listOf(
    preset("Classic", "Slanted, brand colors", 8, "Slanted", "Brand", "Tonal", "Right", "Off"),
    preset("Material", "Rounded and themed", 14, "Rounded", "Themed", "Tonal", "Right", "Card"),
    preset("Bubbly", "Pills and a cookie clock", 24, "Pill", "Themed", "Vibrant", "Center", "Cookie"),
    preset("Calm", "Square and muted", 4, "Square", "Themed", "Neutral", "Left", "Off"))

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
fun SetupScreen(theme: Theme) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(Accounts.name) }
    val first = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(step) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Column(Modifier.fillMaxSize().background(theme.surface).padding(48.dp),
        Arrangement.Center, Alignment.CenterHorizontally) {
        BasicText(if (step == 0) "Hi! What's your name?" else "Pick a look", style = TextStyle(theme.content, 40.sp))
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
        } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            presets.forEachIndexed { i, p ->
                Tile(theme, Modifier.weight(1f).height(240.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier), {
                    Accounts.rename(name.trim().ifEmpty { "Aether" })
                    p.values.forEach { (k, v) -> Cfg[k] = v }
                    Cfg["setup"] = "done"
                }) { ink ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            repeat(4) { n ->
                                Box(Modifier.size(28.dp, 72.dp).clip(RoundedCornerShape(p.corner.dp))
                                    .background(theme.accents[n % 3]))
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        BasicText(p.name, style = TextStyle(ink, 24.sp))
                        BasicText(p.about, style = TextStyle(ink.copy(alpha = .7f), 14.sp))
                    }
                }
            }
        }
    }
}

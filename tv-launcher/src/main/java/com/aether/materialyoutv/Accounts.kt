package com.aether.materialyoutv

import android.content.Context
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.activity.compose.BackHandler
import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*

/** A small copy of a picture, so large photos don't fill the TV's memory. */
private fun thumbnail(path: String): ImageBitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    o.inSampleSize = (minOf(o.outWidth, o.outHeight) / 256).coerceAtLeast(1)
    o.inJustDecodeBounds = false
    BitmapFactory.decodeFile(path, o)?.asImageBitmap()
}.getOrNull()

/** The one local profile: a name and a picture. */
object Accounts {
    private lateinit var app: Context
    private val store get() = app.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    private var cache: Pair<String, ImageBitmap?>? = null

    fun init(c: Context) { app = c; Cfg.prefs = c.getSharedPreferences("cfg", Context.MODE_PRIVATE) }
    val name get() = store.getString("guestname", "Aether")!!
    fun rename(n: String) { store.edit().putString("guestname", n).apply(); Cfg.rev++ }
    val picture get() = store.getString("photo", "")!!
    fun setPicture(path: String) { store.edit().putString("photo", path).apply(); cache = null; Cfg.rev++ }
    fun photo(): ImageBitmap? = picture.takeIf { it.isNotEmpty() }?.let { path ->
        (cache?.takeIf { it.first == path } ?: (path to thumbnail(path)).also { cache = it }).second
    }
}

@Composable
fun AccountsScreen(theme: Theme, done: () -> Unit) {
    val c = LocalContext.current
    Cfg.rev
    var picking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(picking) { withFrameNanos { }; withFrameNanos { }; runCatching { first.requestFocus() } }
    if (picking) {
        BackHandler { picking = false }
        val pictures = remember { listOf("") + avatars(c).map { it.path } }
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize().background(theme.container),
            contentPadding = PaddingValues(73.dp, 5.dp, 72.dp, 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(pictures.size) { i ->
                val path = pictures[i]
                val image = remember(path) { if (path.isEmpty()) null else thumbnail(path) }
                Avatar(image, theme, if (i == 0) Modifier.focusRequester(first) else Modifier) {
                    Accounts.setPicture(path); picking = false
                }
            }
        }
        return
    }
    var name by remember { mutableStateOf(Accounts.name) }
    var typing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val latest by rememberUpdatedState(name)
    fun save() { Accounts.rename(latest.trim().ifEmpty { "Aether" }) }
    DisposableEffect(Unit) { onDispose { save() } }
    Box(Modifier.fillMaxSize().background(theme.container)) {
        Avatar(Accounts.photo(), theme, Modifier.offset(380.dp, 170.dp).size(200.dp).focusRequester(first)) { picking = true }
        BasicTextField(name, { name = it.take(14) },
            Modifier.offset(380.dp, 405.dp).size(200.dp, 50.dp).onFocusChanged { typing = it.isFocused }
                .onPreviewKeyEvent {
                    if (it.key != Key.DirectionUp) false
                    else { if (it.type == KeyEventType.KeyDown) focus.moveFocus(FocusDirection.Up); true }
                }
                .background(theme.content, RoundedCornerShape(25.dp))
                .border(if (typing) 4.dp else 0.dp, if (typing) Color.White else Color.Transparent, RoundedCornerShape(25.dp))
                .padding(12.dp, 8.dp),
            textStyle = TextStyle(theme.container, 26.sp, FontWeight.Bold, textAlign = TextAlign.Center),
            singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save(); done() }))
    }
}

@Composable
private fun Avatar(image: ImageBitmap?, theme: Theme, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val corner by animateDpAsState(if (focused) 56.dp else 100.dp, spring(0.55f), label = "corner")
    Box(modifier.aspectRatio(1f).onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(corner))
        .background(theme.content).border(if (focused) 6.dp else 0.dp,
            if (focused) Color.White else Color.Transparent, RoundedCornerShape(corner))
        .clickable(onClick = onClick), Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else BasicText(Accounts.name.take(1).uppercase(), style = TextStyle(theme.container, 72.sp, FontWeight.Bold))
    }
}

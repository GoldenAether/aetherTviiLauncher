package com.aether.materialyoutv

import android.content.Context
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
    var name by remember { mutableStateOf(Accounts.name) }
    var typing by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val pictures = remember { listOf("") + wallpapers(c).map { it.path } }
    fun save() { Accounts.rename(name.trim().ifEmpty { "Aether" }) }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }

    Column(Modifier.fillMaxSize().background(theme.surface).padding(48.dp, 27.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText("Your profile", style = TextStyle(theme.content, 36.sp))
        Spacer(Modifier.height(16.dp))
        BasicTextField(name, { name = it.take(20) },
            Modifier.width(420.dp).focusRequester(first).onFocusChanged { typing = it.isFocused }
                .onPreviewKeyEvent {
                    if (it.key != Key.DirectionDown) false
                    else { if (it.type == KeyEventType.KeyDown) focus.moveFocus(FocusDirection.Down); true }
                }
                .border(if (typing) 3.dp else 1.dp, theme.content, RoundedCornerShape(28.dp)).padding(24.dp, 14.dp),
            textStyle = TextStyle(theme.content, 24.sp), singleLine = true, cursorBrush = SolidColor(theme.content),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save(); done() }))
        var saving by remember { mutableStateOf(false) }
        BasicText("Save", Modifier.padding(12.dp).onFocusChanged { saving = it.isFocused }
            .clip(RoundedCornerShape(24.dp)).background(if (saving) theme.content else theme.container)
            .clickable { save(); done() }.padding(40.dp, 10.dp),
            TextStyle(if (saving) Color.Black else theme.content, 20.sp))
        BasicText("Picture (add more to the Pictures folder)", style = TextStyle(theme.content, 16.sp))
        LazyVerticalGrid(GridCells.Fixed(6), Modifier.padding(top = 12.dp),
            contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(pictures.size) { i ->
                val path = pictures[i]
                var focused by remember { mutableStateOf(false) }
                val image = remember(path) { if (path.isEmpty()) null else thumbnail(path) }
                Box(Modifier.aspectRatio(1f).onFocusChanged { focused = it.isFocused }
                    .clip(if (focused) RoundedCornerShape(24.dp) else CircleShape).background(theme.container)
                    .border(if (focused || path == Accounts.picture) 4.dp else 0.dp,
                        if (focused || path == Accounts.picture) theme.content else Color.Transparent,
                        if (focused) RoundedCornerShape(24.dp) else CircleShape)
                    .clickable { Accounts.setPicture(path) }, Alignment.Center) {
                    if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Image(painterResource(R.drawable.ic_person), "Default", Modifier.size(48.dp))
                }
            }
        }
    }
}

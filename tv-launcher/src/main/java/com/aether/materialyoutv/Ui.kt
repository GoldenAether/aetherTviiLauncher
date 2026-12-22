package com.aether.materialyoutv

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Rounded parallelogram; the outer ends of a row stay straight. */
private fun slant(left: Boolean, right: Boolean) = GenericShape { s: Size, _ ->
    val k = s.width * 0.17f
    val r = s.width * 0.16f
    val p = listOf(Offset(if (left) k else 0f, 0f), Offset(s.width, 0f),
        Offset(if (right) s.width - k else s.width, s.height), Offset(0f, s.height))
    fun toward(a: Offset, b: Offset) = a + (b - a) * (r / (b - a).getDistance())
    p.forEachIndexed { i, c ->
        val from = toward(c, p[(i + 3) % 4])
        val to = toward(c, p[(i + 1) % 4])
        if (i == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
        quadraticTo(c.x, c.y, to.x, to.y)
    }
    close()
}

private fun text(color: Color, size: Int) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
private fun Card(color: Color, shape: Shape, lift: Int, modifier: Modifier = Modifier,
                 onClick: () -> Unit, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val up by animateDpAsState(if (focused) lift.dp else 0.dp,
        spring(dampingRatio = 0.55f, stiffness = 400f), label = "lift")
    Box(
        modifier.zIndex(if (focused) 1f else 0f).width(161.dp).height(219.dp + up.coerceAtLeast(0.dp))
            .onFocusChanged { focused = it.isFocused }
            .clip(shape).background(color)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        Alignment.Center
    ) { content() }
}

@Composable
private fun AppCard(app: App, shape: Shape, lift: Int, modifier: Modifier, open: (App) -> Unit) =
    Card(app.color, shape, lift, modifier, { open(app) }) {
        Image(app.image, app.label, Modifier.width(100.dp).height(80.dp), contentScale = ContentScale.Fit)
    }

@Composable
private fun RoundButton(label: String, theme: Theme, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val size by animateDpAsState(if (focused) 86.dp else 75.dp, spring(0.55f), label = "size")
    Box(modifier.size(size).onFocusChanged { focused = it.isFocused }.clip(CircleShape)
        .background(theme.container)
        .border(if (focused) 3.dp else 0.dp, if (focused) theme.content else Color.Transparent, CircleShape)
        .clickable(onClick = onClick), Alignment.Center) {
        BasicText(label, style = text(theme.content, 38))
    }
}

@Composable
fun Launcher(apps: List<App>, theme: Theme, screen: Screen, go: (Screen) -> Unit, open: (App) -> Unit) {
    if (screen == Screen.Accounts || screen == Screen.Settings) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Box(Modifier.fillMaxSize().background(theme.container).focusRequester(focus).focusable(), Alignment.Center) {
            BasicText(if (screen == Screen.Accounts) "Accounts\ncoming soon"
                else "Settings and\nCustomization\ncoming soon", style = text(theme.content, 64))
        }
        return
    }
    val drawer = screen == Screen.Apps
    val favs = remember(apps) { pickFavorites(apps) }
    val dockFocus = remember { FocusRequester() }
    val drawerFocus = remember { FocusRequester() }
    val allFocus = remember { FocusRequester() }
    var wasDrawer by remember { mutableStateOf(false) }
    LaunchedEffect(drawer) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { (if (drawer) drawerFocus else if (wasDrawer) allFocus else dockFocus).requestFocus() }
        wasDrawer = drawer
    }
    val dockTop by animateDpAsState(if (drawer) 0.dp else 260.dp, spring(0.75f, 300f), label = "dock")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF5B7095), Color(0xFFD89A55), Color(0xFF2A2018))))) {
        theme.wallpaper?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (!drawer) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton("☺", theme, Modifier) { go(Screen.Accounts) }
                Spacer(Modifier.width(16.dp))
                BasicText("Aether", style = text(theme.content, 24))
            }
            RoundButton("⚙", theme, Modifier.align(Alignment.TopEnd).padding(10.dp)) { go(Screen.Settings) }
            Clock(theme, Modifier.align(Alignment.TopEnd).padding(top = 140.dp, end = 10.dp))
        }
        if (drawer) {
            Box(Modifier.padding(top = 219.dp).fillMaxSize()
                .background(theme.container, RoundedCornerShape(28.dp)))
        }
        // Dock: 41 dp of headroom above the cards for the focus lift.
        LazyRow(Modifier.offset(y = dockTop.coerceAtLeast(0.dp)).fillMaxWidth().height(if (drawer) 219.dp else 280.dp),
            horizontalArrangement = Arrangement.spacedBy((-28).dp), verticalAlignment = Alignment.Bottom) {
            itemsIndexed(favs) { i, app ->
                AppCard(app, slant(i != 0, true), if (drawer) 0 else 41,
                    if (i == 0) Modifier.focusRequester(dockFocus) else Modifier, open)
            }
            item {
                Card(theme.container, slant(true, false), if (drawer) 0 else 41,
                    Modifier.focusRequester(allFocus),
                    { go(if (drawer) Screen.Home else Screen.Apps) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(2) { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(2) { col ->
                                    Box(Modifier.size(46.dp).background(theme.content,
                                        if (row == 1 && col == 1) CircleShape else RoundedCornerShape(10.dp)))
                                }
                            }
                        }
                    }
                }
            }
        }
        if (drawer) {
            LazyRow(Modifier.padding(top = 245.dp).fillMaxWidth().height(245.dp),
                horizontalArrangement = Arrangement.spacedBy((-28).dp), verticalAlignment = Alignment.Bottom) {
                itemsIndexed(apps) { i, app ->
                    AppCard(app, slant(i != 0, i != apps.lastIndex), 26,
                        if (i == 0) Modifier.focusRequester(drawerFocus) else Modifier, open)
                }
            }
        }
    }
}

@Composable
private fun Clock(theme: Theme, modifier: Modifier) {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
    Column(modifier, horizontalAlignment = Alignment.End) {
        BasicText(SimpleDateFormat("MMMM d, yyyy", Locale.US).format(now), style = text(theme.content, 24))
        BasicText(SimpleDateFormat("h:mma", Locale.US).format(now), style = text(theme.content, 92))
    }
}

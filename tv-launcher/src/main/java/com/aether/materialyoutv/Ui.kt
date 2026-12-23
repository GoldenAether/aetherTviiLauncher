package com.aether.materialyoutv

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalTextApi::class)
private fun bold(id: Int) = FontFamily(Font(id, FontWeight.Bold,
    variationSettings = FontVariation.Settings(FontVariation.weight(700))))
private val shade = Shadow(Color(0xCC000000), Offset(0f, 2f), 12f)
private val nunito = bold(R.font.nunito)
private val inter = bold(R.font.inter)
private fun text(color: Color, size: Int, font: FontFamily = nunito) = TextStyle(color = color,
    fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = font, textAlign = TextAlign.Center)

/** Polygon with rounded corners. */
private fun rounded(p: List<Offset>, r: Float) = Path().apply {
    fun toward(a: Offset, b: Offset) = a + (b - a) * (r / (b - a).getDistance())
    p.forEachIndexed { i, c ->
        val from = toward(c, p[(i + p.size - 1) % p.size])
        val to = toward(c, p[(i + 1) % p.size])
        if (i == 0) moveTo(from.x, from.y) else lineTo(from.x, from.y)
        quadraticTo(c.x, c.y, to.x, to.y)
    }
    close()
}

/**
 * A 135 dp slot. The card is drawn 28 dp wider at the top, as in the mockup.
 * Focus grows the shape (not the logo): side each way, up and down as given.
 */
@Composable
private fun Card(pitch: Int, high: Int, colors: List<Color>, first: Boolean, last: Boolean, rest: Int, side: Int, up: Int, down: Int,
                 modifier: Modifier, onClick: () -> Unit,
                 squeezeLeft: Boolean = false, squeezeRight: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val sl by animateFloatAsState(if (squeezeLeft) 1f else 0f, spring(0.6f, 450f), label = "left")
    val sr by animateFloatAsState(if (squeezeRight) 1f else 0f, spring(0.6f, 450f), label = "right")
    var focused by remember { mutableStateOf(false) }
    val f by animateFloatAsState(if (focused) 1f else 0f, spring(0.6f, 450f), label = "focus")
    Box(modifier.zIndex(if (focused) 1f else 0f).width(pitch.dp).fillMaxHeight()
        .onFocusChanged { focused = it.isFocused }
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
        .drawBehind {
            val d = 1.dp.toPx()
            val shape = "Slanted"
            val k = if (shape == "Slanted") 28 * d else 0f
            val gap = if (shape == "Slanted") 0f else 5 * d
            val g = side * d * f
            val top = (rest - up * f) * d
            val bottom = (rest + high + down * f) * d
            val left = (if (first) -4 * d else 0f) - (if (first) 0f else g) + gap + sl * side * d
            val right = (if (last) size.width + 11 * d else size.width) + (if (last) 0f else g) - gap - sr * side * d
            // Sides stay on the same slant line at any height, so neighbors stay parallel.
            val slope = k / (219 * d)
            val base = (rest + high) * d
            val kt = slope * (base - top)
            val kb = slope * (base - bottom)
            val path = rounded(listOf(
                Offset(left + if (first) 0f else kt, top),
                Offset(right + if (last) 0f else kt, top),
                Offset(right + if (last) 0f else kb, bottom),
                Offset(left + if (first) 0f else kb, bottom)), (if (shape == "Pill") 66 else if (shape == "Square") 8 else 30) * d)
            if (colors.size == 1) drawPath(path, colors[0])
            else drawPath(path, Brush.linearGradient(colors, Offset(right, top), Offset(left, bottom)))
        }) {
        // Logo stays centered in the card as it grows.
        Box(Modifier.offset(x = (14 + (sl - sr) * side / 2).dp, y = (rest + (down - up) * f / 2).dp).width(pitch.dp).height(high.dp),
            Alignment.Center, content = content)
    }
}

@Composable
private fun Logo(app: App, tint: Color) {
    val z = when (Cfg["iconsize","Medium"]) { "Small" -> 0.8f; "Large" -> 1.25f; "Huge" -> 1.5f; else -> 1f }
    val art = app.art
    if (art != null) Image(painterResource(art.logo), app.label, Modifier.requiredSize((art.w * z).dp, (art.h * z).dp),
        colorFilter = if (Cfg["icons", "Brand"] == "Themed" && art.logo != R.drawable.youtube) ColorFilter.tint(Color.White) else null,
        contentScale = ContentScale.Fit)
    else Image(app.image, app.label, Modifier.requiredSize(((if (app.tinted) 124 else 112) * z).dp, ((if (app.tinted) 124 else 84) * z).dp), contentScale = ContentScale.Fit,
        colorFilter = if (app.tinted) ColorFilter.tint(Color.White) else null)
}

@Composable
private fun RoundButton(icon: Int, theme: Theme, modifier: Modifier, inner: Int, photo: ImageBitmap? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val size by animateDpAsState(if (focused) 86.dp else 75.dp, spring(0.55f), label = "size")
    Box(modifier.size(75.dp).onFocusChanged { focused = it.isFocused }
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick), Alignment.Center) {
        Box(Modifier.requiredSize(size).drawBehind { drawCircle(theme.container) }, Alignment.Center) {
            if (photo == null) Image(painterResource(icon), null, Modifier.size(inner.dp))
            else Image(photo, null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun Launcher(apps: List<App>, theme: Theme, screen: Screen, go: (Screen) -> Unit, open: (App) -> Unit) {
    // Lay everything out on the 960 x 540 mockup grid, whatever density the TV reports.
    val width = LocalContext.current.resources.displayMetrics.widthPixels
    CompositionLocalProvider(LocalDensity provides Density(width / 960f, 1f)) {
        Content(apps, theme, screen, go, open)
    }
}

@Composable
private fun Content(apps: List<App>, theme: Theme, screen: Screen, go: (Screen) -> Unit, open: (App) -> Unit) {
    Cfg.rev
    if (Cfg["setup", ""] != "done") { SetupScreen(apps, theme); return }
    if (screen == Screen.Settings) { SettingsScreen(apps, theme); return }
    if (screen == Screen.Accounts) { AccountsScreen(theme) { go(Screen.Home) }; return }
    if (screen == Screen.Player) { PlayerScreen(theme); return }
    val drawer = screen == Screen.Apps
    val pitch = 135
    val high = when (Cfg["size","Medium"]) { "Small" -> 175; "Large" -> 260; else -> 219 }
    val clock = Cfg["clock","Right"]
    val favs = remember(apps) { pickFavorites(apps) }
    var opening by remember { mutableStateOf<Opening?>(null) }
    val start: (Opening) -> Unit = { if (opening == null) opening = it }
    val dockAt = remember { mutableIntStateOf(-1) }
    val drawerAt = remember { mutableIntStateOf(-1) }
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
    val dockTop by animateDpAsState(if (drawer) 0.dp else (540 - high).dp, spring(0.8f, 300f), label = "dock")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF5B7095), Color(0xFFD89A55), Color(0xFF2A2018))))) {
        theme.wallpaper?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (!drawer) {
            RoundButton(R.drawable.ic_person, theme, Modifier.offset(10.dp, 10.dp), 48, Accounts.photo()) { go(Screen.Accounts) }
            BasicText(Accounts.name, Modifier.offset(101.dp, 31.dp), style = text(theme.content, 24).copy(shadow = shade))
            NowPlayingPill(theme, Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) { go(Screen.Player) }
            RoundButton(R.drawable.gear, theme, Modifier.offset(875.dp, 10.dp), 48) { go(Screen.Settings) }
            if (clock != "Hidden") Clock(theme, Modifier.align(when (clock) {
                "Left" -> Alignment.TopStart; "Center" -> Alignment.TopCenter; else -> Alignment.TopEnd
            }).padding(horizontal = 10.dp), when (clock) { "Left" -> Alignment.Start; "Center" -> Alignment.CenterHorizontally; else -> Alignment.End })
        } else {
            Box(Modifier.fillMaxSize().drawBehind {
                val d = 1.dp.toPx()
                drawRoundRect(theme.surface, Offset(0f, high.coerceAtMost(219) * d), size.copy(height = size.height - high.coerceAtMost(219) * d), CornerRadius(28 * d))
                drawPath(rounded(listOf(Offset(842 * d, 0f), Offset(size.width, 0f),
                    Offset(size.width, 270 * d), Offset(797 * d, 270 * d)), 28 * d), theme.surface)
            })
        }
        val h = if (drawer) high.coerceAtMost(219) else high
        val grow = if (drawer) 0 else 1
        val y = dockTop.coerceAtLeast(0.dp) - 70.dp
        // Pinned to the right edge, outside the scrolling row.
        Box(Modifier.zIndex(if (favs.size > 6 || dockAt.intValue == favs.size) 1f else 0f).offset(814.dp, y).width(135.dp).height((h + 70).dp)) {
            Card(pitch, h, listOf(theme.surface), false, true, 70, 24 * grow, 61 * grow, 0,
                Modifier.focusRequester(allFocus).onFocusChanged {
                    if (it.isFocused) dockAt.intValue = favs.size else if (dockAt.intValue == favs.size) dockAt.intValue = -1
                }, { go(if (drawer) Screen.Home else Screen.Apps) }, squeezeLeft = dockAt.intValue == favs.size - 1) {
                Image(painterResource(R.drawable.apps), "All apps", Modifier.size(104.dp), colorFilter = ColorFilter.tint(theme.content))
            }
        }
        CardRow(favs, theme, h, 70, 24 * grow, 61 * grow, 0, dockFocus, false, start,
            Modifier.offset(y = y).fillMaxWidth().height((h + 70).dp), dockAt)
        if (drawer) CardRow(apps, theme, h, 38, 20, 25, 26, drawerFocus, true, start,
            Modifier.offset(y = (h + 13).dp).fillMaxWidth().height((h + 76).dp), drawerAt)
        opening?.let { Expand(it, theme, open) { opening = null } }
    }
}

private class Opening(val app: App, val colors: List<Color>, val x: Float, val y: Float, val h: Float)

/** The clicked card springs out to fill the screen, then the app opens. */
@Composable
private fun Expand(o: Opening, theme: Theme, open: (App) -> Unit, done: () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(o) {
        t.animateTo(1f, spring(0.75f, 220f))
        open(o.app)
        delay(1200)
        done()
    }
    fun mix(a: Float, b: Float) = a + (b - a) * t.value
    Box(Modifier.fillMaxSize().drawBehind {
        val d = 1.dp.toPx()
        val path = rounded(listOf(
            Offset(mix(o.x + 28, 0f) * d, mix(o.y, 0f) * d), Offset(mix(o.x + 163, 960f) * d, mix(o.y, 0f) * d),
            Offset(mix(o.x + 135, 960f) * d, mix(o.y + o.h, 540f) * d), Offset(mix(o.x, 0f) * d, mix(o.y + o.h, 540f) * d)),
            (30 * (1 - t.value)).coerceAtLeast(0.1f) * d)
        if (o.colors.size == 1) drawPath(path, o.colors[0]) else drawPath(path, Brush.linearGradient(o.colors))
    }) {
        Box(Modifier.offset((mix(o.x + 81.5f, 480f) - 90).dp, (mix(o.y + o.h / 2, 270f) - 60).dp).size(180.dp, 120.dp),
            Alignment.Center) { Logo(o.app, theme.content) }
    }
}

@Composable
private fun CardRow(list: List<App>, theme: Theme, h: Int, rest: Int, side: Int, up: Int, down: Int,
                    first: FocusRequester, ends: Boolean, open: (Opening) -> Unit, modifier: Modifier,
                    focus: MutableIntState) {
    val state = rememberLazyListState()
    var has by remember { mutableStateOf(false) }
    var at by remember { mutableIntStateOf(0) }
    val themed = Cfg["icons", "Brand"] == "Themed"
    LaunchedEffect(at) { if (!ends && list.size > 6 && at > 5) state.animateScrollToItem(at - 5) }
    val refs = remember(list.size) { List(list.size) { FocusRequester() } }
    LaunchedEffect(Remote.jump) {
        if (has && Remote.jump != 0 && list.isNotEmpty()) {
            val t = if (Remote.jump > 0) list.lastIndex else 0
            state.scrollToItem(t); withFrameNanos { }
            runCatching { refs[t].requestFocus() }
        }
        if (has) Remote.jump = 0
    }
    LazyRow(modifier.onFocusChanged { has = it.hasFocus }, state,
        PaddingValues(start = 4.dp, end = if (ends) 30.dp else 146.dp)) {
        itemsIndexed(list) { i, app ->
            var spot by remember { mutableStateOf(Offset.Zero) }
            val d = LocalDensity.current.density
            val colors = if (themed) listOf(theme.accents[i % 3]) else app.colors
            Card(135, h, colors, i == 0, ends && i == list.lastIndex, rest, side, up, down,
                Modifier.onGloballyPositioned { spot = it.positionInRoot() }.focusRequester(refs[i]).then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                    .onFocusChanged { if (it.isFocused) { Remote.app = app; at = i; focus.intValue = i }
                    else if (focus.intValue == i) focus.intValue = -1 }, { open(Opening(app, colors, spot.x / d, spot.y / d + rest, h.toFloat())) },
                squeezeLeft = focus.intValue >= 0 && focus.intValue == i - 1,
                squeezeRight = focus.intValue == i + 1) { Logo(app, theme.content) }
        }
    }
}

@Composable
private fun Clock(theme: Theme, modifier: Modifier, align: Alignment.Horizontal) {
    val now by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
    fun fmt(p: String) = SimpleDateFormat(p, Locale.US).format(now)
    val style = Cfg["clockbg", "Off"]
    val ink = if (style == "Off") theme.content else theme.container
    if (style == "Cookie") {
        // Scalloped shape with stacked digits, like the Google clock widget.
        Box(modifier.offset(y = 88.dp).size(220.dp).drawBehind {
            cookie(theme.content)
        }, Alignment.Center) {
            BasicText(fmt("hh") + "\n" + fmt("mm"), style = text(ink, 76).copy(lineHeight = 74.sp))
        }
        return
    }
    Column(modifier.offset(y = if (style == "Off") 138.dp else 120.dp).drawBehind {
        if (style != "Off") drawRoundRect(theme.content,
            cornerRadius = CornerRadius(if (style == "Pill") size.height / 2 else 32.dp.toPx()))
    }.padding(horizontal = if (style == "Off") 0.dp else 28.dp, vertical = if (style == "Off") 0.dp else 10.dp),
        horizontalAlignment = align) {
        BasicText(fmt("MMMM d, yyyy"), style = text(ink, 24))
        BasicText(fmt("h:mma"), Modifier.offset(y = (-6).dp), style = text(ink, 100))
    }
}

/** The scalloped clock shape. */
fun DrawScope.cookie(color: Color) {
    val path = Path()
    for (n in 0..360) {
        val t = Math.toRadians(n.toDouble())
        val r = size.minDimension / 2 * (0.95 + 0.05 * kotlin.math.cos(12 * t))
        val x = center.x + (r * kotlin.math.cos(t)).toFloat()
        val y = center.y + (r * kotlin.math.sin(t)).toFloat()
        if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color)
}

package com.aether.materialyoutv

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

/** Android only shows other apps' media sessions to an approved notification listener. */
class MediaListener : NotificationListenerService() {
    override fun onCreate() { super.onCreate(); Accounts.init(applicationContext); Link.start(applicationContext) }
}

private class Now(val control: MediaController, val title: String, val artist: String,
                  val art: ImageBitmap?, val playing: Boolean, val progress: Float)

@Composable
private fun nowPlaying(): Now? {
    val c = LocalContext.current
    val now by produceState<Now?>(null) {
        val manager = c.getSystemService(MediaSessionManager::class.java)
        while (true) {
            value = runCatching {
                val all = manager.getActiveSessions(ComponentName(c, MediaListener::class.java))
                val s = all.find { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull()
                val m = s?.metadata
                if (s == null || m == null) null else {
                    val st = s.playbackState
                    val playing = st?.state == PlaybackState.STATE_PLAYING
                    val length = m.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    var pos = st?.position ?: 0L
                    if (playing && st != null) pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
                    val art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    Now(s, m.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Unknown",
                        m.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "", art?.asImageBitmap(), playing,
                        if (length > 0) (pos.toFloat() / length).coerceIn(0f, 1f) else 0f)
                }
            }.getOrNull()
            delay(1000)
        }
    }
    return now
}

@Composable
fun NowPlayingPill(theme: Theme, modifier: Modifier, open: () -> Unit) {
    val now = nowPlaying() ?: return
    var focused by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (focused) 380.dp else 300.dp, spring(0.6f), label = "pill")
    val beat by rememberInfiniteTransition(label = "beat").animateFloat(0.3f, 1f,
        infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "bar")
    Row(modifier.width(width).height(52.dp).onFocusChanged { focused = it.isFocused }
        .clip(RoundedCornerShape(26.dp)).background(if (focused) theme.content else theme.surface)
        .clickable(onClick = open).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val ink = if (focused) theme.surface else theme.content
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(theme.container)) {
            now.art?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        BasicText(now.title, Modifier.weight(1f).padding(horizontal = 12.dp), TextStyle(ink, 18.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(26.dp).drawBehind {
            listOf(0.7f, 1f, 0.5f).forEachIndexed { i, h ->
                val tall = size.height * if (now.playing) h * (if (i == 1) beat else 1.3f - beat) else 0.2f
                drawRoundRect(ink, Offset(i * size.width / 3, (size.height - tall) / 2),
                    Size(size.width / 5, tall), CornerRadius(8f))
            }
        })
    }
}

private fun DrawScope.triangle(color: Color, x: Float, w: Float, forward: Boolean) = drawPath(Path().apply {
    val h = size.height
    moveTo(if (forward) x else x + w, h * .3f)
    lineTo(if (forward) x + w else x, h * .5f)
    lineTo(if (forward) x else x + w, h * .7f)
    close()
}, color)

@Composable
private fun Control(theme: Theme, wide: Int, modifier: Modifier, onClick: () -> Unit, icon: DrawScope.(Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val corner by animateDpAsState(if (focused) 24.dp else 48.dp, spring(0.55f), label = "corner")
    val width by animateDpAsState((if (focused) wide + 28 else wide).dp, spring(0.55f), label = "width")
    val ink = if (focused) theme.surface else theme.content
    Box(modifier.width(width).height(96.dp).onFocusChanged { focused = it.isFocused }
        .clip(RoundedCornerShape(corner)).background(if (focused) theme.content else theme.container)
        .clickable(onClick = onClick).drawBehind { icon(ink) })
}

@Composable
fun PlayerScreen(theme: Theme) {
    val now = nowPlaying()
    val first = remember { FocusRequester() }
    LaunchedEffect(now != null) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(theme.surface).padding(56.dp), Alignment.Center) {
        if (now == null) {
            BasicText("Nothing is playing", style = TextStyle(theme.content, 32.sp))
            return@Box
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(320.dp).clip(RoundedCornerShape(48.dp)).background(theme.container)) {
                now.art?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.padding(start = 48.dp).weight(1f)) {
                BasicText(now.title, style = TextStyle(theme.content, 38.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(now.artist, style = TextStyle(theme.content.copy(alpha = .7f), 24.sp), maxLines = 1)
                Box(Modifier.padding(vertical = 32.dp).fillMaxWidth().height(16.dp).drawBehind {
                    drawRoundRect(theme.container, cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(theme.content, size = Size(size.width * now.progress, size.height), cornerRadius = CornerRadius(size.height / 2))
                })
                val t = now.control.transportControls
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Control(theme, 96, Modifier, { t.skipToPrevious() }) { c ->
                        val u = size.width / 10
                        drawRect(c, Offset(u * 3.2f, size.height * .3f), Size(u * .7f, size.height * .4f))
                        triangle(c, u * 4f, u * 3f, false)
                    }
                    Control(theme, 150, Modifier.focusRequester(first), { if (now.playing) t.pause() else t.play() }) { c ->
                        if (now.playing) for (x in listOf(-18f, 6f)) drawRect(c,
                            Offset(center.x + x.dp.toPx(), size.height * .3f), Size(12.dp.toPx(), size.height * .4f))
                        else triangle(c, center.x - 16.dp.toPx(), 38.dp.toPx(), true)
                    }
                    Control(theme, 96, Modifier, { t.skipToNext() }) { c ->
                        val u = size.width / 10
                        triangle(c, u * 3f, u * 3f, true)
                        drawRect(c, Offset(u * 6.1f, size.height * .3f), Size(u * .7f, size.height * .4f))
                    }
                }
            }
        }
    }
}

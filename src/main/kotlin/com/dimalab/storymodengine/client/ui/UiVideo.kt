package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.video.VideoOptions
import com.dimalab.storymodengine.client.video.VideoPlayer
import com.dimalab.storymodengine.client.video.VideoPlayers
import com.dimalab.storymodengine.client.video.VideoSource
import kotlinx.coroutines.isActive

@Composable
fun Video(
    source: String,
    id: String? = null,
    autoplay: Boolean = true,
    loop: Boolean = false,
    volume: Float = 1f,
    muted: Boolean = false,
    fit: UiImageFit = UiImageFit.CONTAIN,
    owner: String = "ui",
    onEnded: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val parsed = remember(source) { VideoSource.parse(source) }
    if (parsed == null) {
        Text("Видео: неверный источник «$source»", id = id, modifier = modifier)
        return
    }
    val player = remember(parsed.key, owner) {
        VideoPlayers.create(parsed, VideoOptions(owner = owner, autoplay = autoplay, loop = loop, volume = volume, muted = muted))
    }
    DisposableEffect(player) {
        onDispose { player.close() }
    }
    player.loop = loop
    player.volume = volume
    player.muted = muted
    player.onEnded = onEnded
    VideoView(player, id, fit, modifier)
}

@Composable
fun VideoView(player: VideoPlayer, id: String? = null, fit: UiImageFit = UiImageFit.CONTAIN, modifier: Modifier = Modifier) {
    var ready by remember(player) { mutableStateOf(player.texture.ready) }
    var failure by remember(player) { mutableStateOf(player.error) }
    LaunchedEffect(player) {
        while (isActive && !ready && failure == null) {
            withFrameNanos { }
            ready = player.texture.ready
            failure = if (player.state == VideoPlayer.State.ERROR) player.error ?: "ошибка" else null
        }
    }
    if (!ready) {
        Box(modifier = modifier.background(0xFF000000.toInt())) {
            val message = failure?.let { "Видео не воспроизводится: $it" }
            if (message != null) {
                Text(message, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).foreground(0xFFFF8A8A.toInt()).textWrap(true))
            }
        }
        return
    }
    Image(player.location.toString(), id = id, modifier = modifier.imageFit(fit).background(0xFF000000.toInt()))
}

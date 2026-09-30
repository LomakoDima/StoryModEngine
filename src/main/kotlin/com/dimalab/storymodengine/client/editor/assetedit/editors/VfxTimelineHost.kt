package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxSession
import com.dimalab.storymodengine.client.ui.Sequencer
import com.dimalab.storymodengine.client.ui.SequencerPlayback
import kotlinx.coroutines.isActive

@Composable
fun VfxTimelineHost(document: VfxDocument, state: VfxEditorState) {
    val session = state.session
    val scene = state.scene
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(document) {
        while (isActive) {
            withFrameNanos { }
            session.sync()
            if (scene.playing) session.timeline.followPlayhead(scene.time)
            tick++
        }
    }
    session.timeline.onTimeChanged = { value -> scene.seek(value) }
    if (session.timeline.workAreaEnd < scene.duration) session.timeline.workAreaEnd = scene.duration
    Sequencer(
        controller = session.timeline,
        playback = SequencerPlayback(
            playing = scene.playing,
            onPlayPause = { scene.playing = !scene.playing },
            onStep = { direction ->
                if (direction > 0) scene.stepOnce() else scene.seek((scene.time - 1f / 20f).coerceAtLeast(0f))
            },
            onRestart = {
                scene.restart(false)
                session.timeline.followPlayhead(0f)
            },
        ),
    )
}

package com.dimalab.storymodengine.client.replay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.withAlpha

object ReplayHud {

    var recording by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf<String?>(null)
        private set

    fun update() {
        recording = when {
            ReplayRecordFlow.countdownLeft > 0 -> "Запись через ${(ReplayRecordFlow.countdownLeft + 19) / 20}…  ·  F9 — отмена"
            ReplayRecorder.active && !ReplayRecorder.thumbnailPending ->
                "REC  ${ReplayRecorder.format(ReplayRecorder.ticks)}  ·  актёров ${ReplayRecorder.actorCount}  ·  F9 — стоп"
            else -> null
        }
        playing = ReplayViewer.status()
    }
}

internal val ReplayHudDefinition = UiHudDefinition("storymodengine:replay", UiHudLayer.TOP, order = 20) { ReplayIndicator() }

@Composable
private fun ReplayIndicator() {
    val recording = ReplayHud.recording
    val playing = ReplayHud.playing
    if (recording == null && playing == null) return
    val theme = LocalUiTheme.current
    val colors = theme.colors
    HudAnchor(HudAlignment.TOP_LEFT) {
        Row(
            modifier = Modifier
                .gap(6f)
                .padding(8f, 3f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(withAlpha(colors.surface, 0xD0))
                .border(1f, if (recording != null) 0xFFE04848.toInt() else withAlpha(colors.border, 0xA0), theme.radius * 2f),
        ) {
            if (recording != null) {
                Text("●", modifier = Modifier.foreground(0xFFE04848.toInt()).fontStyle(bold = true))
                Text(recording, modifier = Modifier.foreground(colors.text).textWrap(false))
            } else if (playing != null) {
                Text("▶", modifier = Modifier.foreground(0xFF6BD68A.toInt()).fontStyle(bold = true))
                Text(playing, modifier = Modifier.foreground(colors.text).textWrap(false))
            }
        }
    }
}

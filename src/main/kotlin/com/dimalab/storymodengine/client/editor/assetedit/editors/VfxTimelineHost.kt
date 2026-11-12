package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.CurveEditor
import com.dimalab.storymodengine.client.ui.GradientEditor
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Sequencer
import com.dimalab.storymodengine.client.ui.SequencerPlayback
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCurveKey
import com.dimalab.storymodengine.client.ui.UiGradientStop
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.width
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.util.Locale
import kotlinx.coroutines.isActive

@Composable
fun VfxTimelineHost(document: VfxDocument, state: VfxEditorState) {
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(2f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).padding(4f, 2f).gap(8f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            SegmentedControl(
                options = listOf("Таймлайн", "Профайлер"),
                selected = state.bottomTab.coerceIn(0, 1),
                onSelect = { state.bottomTab = it },
                segmentWidth = 66f,
            )
        }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
            if (state.bottomTab == 1) {
                Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).scrollable(vertical = true)) {
                    ProfilerPanel(document, state)
                }
            } else {
                VfxEmitterTimeline(document, state)
            }
        }
    }
}

@Composable
private fun ProfilerPanel(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val scene = state.scene
    val total = scene.particleCount
    val budget = VfxTree.number(document.root, "max", 4000.0).toInt().coerceAtLeast(1)
    val renderer = com.dimalab.storymodengine.client.vfx.preview.VfxPreviewRenderer
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(8f)) {
            Stat("Частиц", "$total / $budget", if (total > budget) colors.danger else colors.text)
            Stat("Пик", scene.peakParticles.toString(), colors.text)
            Stat("Симуляция", "${format(scene.simulationMillis)} мс", if (scene.simulationMillis > 1f) colors.danger else colors.text)
            Stat("Вершин", renderer.lastVertices.toString(), colors.text)
            Stat("Драв-коллов", renderer.lastDrawCalls.toString(), colors.text)
            Stat("Овердро", "×${format(renderer.lastCoverage)}", if (renderer.lastCoverage > 6f) colors.danger else colors.text)
        }
        for (stats in scene.emitterStats) {
            val fraction = if (stats.max > 0) stats.particles / stats.max.toFloat() else 0f
            Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f)) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text(
                        stats.name,
                        modifier = Modifier.width(UiLength.Px(90f)).textStyle(UiTextRole.CAPTION)
                            .foreground(if (stats.muted) colors.textMuted else colors.text)
                            .textOverflow(UiTextOverflow.ELLIPSIS),
                    )
                    Text("${stats.particles} / ${stats.max}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).width(UiLength.Px(70f)))
                    Text("пик ${stats.peak}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).width(UiLength.Px(56f)))
                    Text("экран ×${format(stats.screenCoverage)}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).grow(1f))
                }
                Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(5f)).background(0xFF13161B.toInt())) {
                    val color = when {
                        fraction >= 0.99f -> 0xFFE5534B.toInt()
                        fraction > 0.75f -> 0xFFF0B84A.toInt()
                        else -> colors.accent
                    }
                    rect(0f, 0f, width * fraction.coerceIn(0f, 1f), height, color, radius = 2f)
                }
            }
        }
        for (warning in warnings(document, state)) {
            Text(warning, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(0xFFF0B84A.toInt()))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Int) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.gap(1f).shrink(false)) {
        Text(label, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        Text(value, modifier = Modifier.textStyle(UiTextRole.BODY).foreground(color))
    }
}

private fun warnings(document: VfxDocument, state: VfxEditorState): List<String> {
    val result = ArrayList<String>()
    val scene = state.scene
    for (stats in scene.emitterStats) {
        if (stats.max > 0 && stats.particles >= stats.max) result += "«${stats.name}» упёрся в лимит ${stats.max} — частицы не рождаются"
        if (stats.screenCoverage > 4f) result += "«${stats.name}» перерисовывает экран ×${format(stats.screenCoverage)} — уменьшите размер или количество"
    }
    if (scene.simulationMillis > 1.5f) result += "Симуляция дороже 1.5 мс на шаг — это заметно на 144 fps"
    if (document.compileError != null) result += "Эффект не компилируется, показан последний рабочий вариант"
    return result
}

private fun format(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

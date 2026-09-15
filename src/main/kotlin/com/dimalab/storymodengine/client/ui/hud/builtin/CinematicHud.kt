package com.dimalab.storymodengine.client.ui.hud.builtin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.HudSuppression
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.transition
import com.dimalab.storymodengine.common.cinematic.state.Subtitle
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay

/** Fade and title card: over every screen, and still drawn when F1 hides the HUD. */
internal val CinematicTopHudDefinition = UiHudDefinition("storymodengine:cinematic", UiHudLayer.TOP) { CinematicTop() }

/** Subtitles sit with the rest of the HUD, inside its safe area. */
internal val SubtitleHudDefinition = UiHudDefinition("storymodengine:subtitles", UiHudLayer.HUD, order = 5) { Subtitles() }

private const val TITLE_CARD_OWNER = "title_card"

/** A title card is a full-screen moment: only the debug screen the developer opened stays. */
private val TitleCardKeepVisible = listOf(VanillaGuiOverlay.DEBUG_TEXT, VanillaGuiOverlay.FPS_GRAPH, VanillaGuiOverlay.RECORD_OVERLAY)

/** Opacity arrives once a tick; this smooths the steps between ticks without lagging behind them. */
private const val TICK_SMOOTHING_MILLIS = 60L

@Composable
private fun CinematicTop() {
    val fade = ClientCinematicHud.fade
    val card = ClientCinematicHud.titleCard
    val cardShowing = card != null && card.opacity() > 0f
    DisposableEffect(cardShowing) {
        if (cardShowing) {
            HudSuppression.hideAllExcept(TITLE_CARD_OWNER, TitleCardKeepVisible)
        }
        onDispose { HudSuppression.release(TITLE_CARD_OWNER) }
    }

    if (fade != null && fade.opacity() > 0f) {
        Box(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .background((0xFF shl 24) or (fade.rgbColor() and 0xFFFFFF))
                .opacity(fade.opacity().coerceIn(0f, 1f))
                .transition("opacity", TICK_SMOOTHING_MILLIS, UiEasing.LINEAR),
        )
    }

    if (card != null && cardShowing) {
        Box(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .background(0xFF000000.toInt())
                .opacity(card.opacity().coerceIn(0f, 1f))
                .transition("opacity", TICK_SMOOTHING_MILLIS, UiEasing.LINEAR),
        ) {
            Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).alignItems(UiAlign.CENTER, UiAlign.START).gap(8f)) {
                Text(card.title().string, modifier = Modifier.fontSize(18f).foreground(0xFFFFFFFF.toInt()).textWrap(false))
                card.subtitle().orElse(null)?.let { subtitle ->
                    Text(subtitle.string, modifier = Modifier.foreground(0xFFD8D8D8.toInt()).textWrap(false))
                }
            }
        }
    }
}

@Composable
private fun Subtitles() {
    val line = ClientCinematicHud.subtitle ?: return
    val opacity = ClientCinematicHud.subtitleOpacity.coerceIn(0f, 1f)
    if (opacity <= 0f) {
        return
    }
    val text = line.speaker()?.let { "$it: ${line.text()}" } ?: line.text()
    val alignment = if (line.position() == Subtitle.Position.TOP) HudAlignment.TOP_CENTER else HudAlignment.BOTTOM_CENTER
    HudAnchor(alignment) {
        Box(
            modifier = Modifier
                .padding(8f, 4f)
                .borderRadius(9f)
                .background(0xA0000000.toInt())
                .opacity(opacity)
                .transition("opacity", TICK_SMOOTHING_MILLIS, UiEasing.LINEAR),
        ) {
            Text(text, modifier = Modifier.foreground((0xFF shl 24) or (line.rgbColor() and 0xFFFFFF)).textWrap(false))
        }
    }
}

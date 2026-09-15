package com.dimalab.storymodengine.client.ui.hud.builtin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.api.dialogue.DialogueMode
import com.dimalab.storymodengine.client.dialogue.DialogueContinueKeyMapping
import com.dimalab.storymodengine.client.dialogue.DialogueLayout
import com.dimalab.storymodengine.client.dialogue.DialogueStyle
import com.dimalab.storymodengine.client.dialogue.HorizontalAnchor
import com.dimalab.storymodengine.client.dialogue.VerticalAnchor
import com.dimalab.storymodengine.client.entity.ClientNpcLookup
import com.dimalab.storymodengine.client.entity.ClientNpcTemplates
import com.dimalab.storymodengine.client.ui.AnimatedVisibility
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Image
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Npc
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTheme
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.backdropBlur
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.clip
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.HudPointerCapture
import com.dimalab.storymodengine.client.ui.hud.HudSuppression
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.hud.hudSafeArea
import com.dimalab.storymodengine.client.ui.margin
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onHoverChange
import com.dimalab.storymodengine.client.ui.onKeyInput
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.transition
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.dialogue.DialogueLine
import com.dimalab.storymodengine.common.dialogue.DialogueSpeakerRegistry
import com.dimalab.storymodengine.common.dialogue.DialogueWindowAnimation
import kotlinx.coroutines.isActive
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay
import org.lwjgl.glfw.GLFW
import kotlin.math.max

internal val DialogueHudDefinition = UiHudDefinition("storymodengine:dialogue", UiHudLayer.HUD, order = 10) { DialogueHud() }

private const val SUPPRESSION_OWNER = "dialogue"

/**
 * While a line is up, the text overlays that would fight it for the same screen space — chat foremost, plus vanilla's
 * subtitles and titles — are hidden. Everything the player needs to keep playing stays.
 */
private val KeepVisible = listOf(
    VanillaGuiOverlay.HOTBAR, VanillaGuiOverlay.CROSSHAIR, VanillaGuiOverlay.PLAYER_HEALTH, VanillaGuiOverlay.ARMOR_LEVEL,
    VanillaGuiOverlay.FOOD_LEVEL, VanillaGuiOverlay.AIR_LEVEL, VanillaGuiOverlay.MOUNT_HEALTH, VanillaGuiOverlay.JUMP_BAR,
    VanillaGuiOverlay.EXPERIENCE_BAR, VanillaGuiOverlay.POTION_ICONS, VanillaGuiOverlay.ITEM_NAME, VanillaGuiOverlay.VIGNETTE,
    VanillaGuiOverlay.SPYGLASS, VanillaGuiOverlay.HELMET, VanillaGuiOverlay.FROSTBITE, VanillaGuiOverlay.PORTAL,
    VanillaGuiOverlay.SLEEP_FADE, VanillaGuiOverlay.SCOREBOARD, VanillaGuiOverlay.PLAYER_LIST, VanillaGuiOverlay.DEBUG_TEXT,
    VanillaGuiOverlay.FPS_GRAPH, VanillaGuiOverlay.RECORD_OVERLAY,
)

/**
 * The dialogue window: the speaker's portrait — the NPC itself when one by that name is loaded or declared, else the
 * portrait texture — their name, the line as the typewriter reveals it, and the choices when there are any. Placed by
 * the style's [DialogueLayout] inside the HUD safe area, entering and leaving with the style's animation.
 *
 * Choices take the pointer: hover or the arrow keys highlight one, and a click, Enter or its digit picks it, while the
 * player can still walk.
 */
@Composable
private fun DialogueHud() {
    val line = ClientDialogueHud.line
    val showing = ClientDialogueHud.visible && line != null
    DisposableEffect(showing) {
        if (showing) {
            HudSuppression.hideAllExcept(SUPPRESSION_OWNER, KeepVisible)
        }
        onDispose { HudSuppression.release(SUPPRESSION_OWNER) }
    }
    HudPointerCapture(showing && ClientDialogueHud.choices.isNotEmpty())
    if (line == null) {
        return
    }

    val style = ClientDialogueHud.style
    val layout = style.layout()
    val safe = hudSafeArea()
    val screenWidth = if (safe.screenWidth > 0f) safe.screenWidth else 427f
    val animation = line.animation() ?: style.animation()
    val duration = if (animation == DialogueWindowAnimation.NONE) 0L else style.animationDurationMs().toLong()

    HudAnchor(anchorOf(layout), offsetX = layout.offsetX().toFloat(), offsetY = layout.offsetY().toFloat()) {
        // The width cap: the panel inside is measured against it and hugs its content up to that.
        Box(modifier = Modifier.width(UiLength.Px(screenWidth * layout.maxWidthFraction()))) {
            AnimatedVisibility(
                visible = showing,
                modifier = Modifier.align(horizontalOf(layout), UiAlign.START),
                durationMillis = duration,
                slideY = if (animation == DialogueWindowAnimation.SLIDE) 14f else 0f,
            ) {
                DialoguePanel(line, style)
            }
        }
    }
}

@Composable
private fun DialoguePanel(line: DialogueLine, style: DialogueStyle) {
    val theme = LocalUiTheme.current
    val speakerId = line.speaker()
    val speaker = speakerId?.let { DialogueSpeakerRegistry.get(it) }
    val displayName = speaker?.displayName() ?: speakerId
    val nameColor = opaque(line.nameColor() ?: speaker?.nameColor() ?: style.speakerColor())
    val showsNpc = speakerId != null && (ClientNpcLookup.find(speakerId) != null || ClientNpcTemplates.get(speakerId) != null)
    val portraitTexture = line.portrait() ?: speaker?.portrait()?.toString()
    val mode = line.mode()
    val choices = ClientDialogueHud.choices
    val revealed = ClientDialogueHud.revealed
    val backgroundAlpha = max((style.backgroundColor() ushr 24) and 0xFF, 0xA8)

    Row(
        modifier = Modifier
            .padding(9f, 8f)
            .gap(9f)
            .alignItems(UiAlign.START, UiAlign.START)
            .borderRadius(8f)
            .backdropBlur(4f)
            .background(withAlpha(style.backgroundColor(), backgroundAlpha))
            .border(1f, 0x26FFFFFF, 8f)
            .onKeyInput { event -> choiceKey(event.key, choices.size) },
    ) {
        if (showsNpc) {
            Box(modifier = Modifier.size(UiLength.Px(34f), UiLength.Px(46f)).borderRadius(6f).background(0x33000000).clip()) {
                Npc(
                    speakerId!!,
                    rotation = UiEntityRotation.Fixed(-18f, 4f),
                    modifier = Modifier.size(UiLength.Fill, UiLength.Fill),
                )
            }
        } else if (portraitTexture != null) {
            Image(portraitTexture, modifier = Modifier.size(UiLength.Px(34f), UiLength.Px(34f)).borderRadius(6f))
        }
        Column(modifier = Modifier.gap(3f)) {
            if (!displayName.isNullOrEmpty()) {
                Text(displayName, modifier = Modifier.foreground(nameColor).fontStyle(bold = true).textWrap(false))
            }
            var message = Modifier
                .foreground(opaque(style.textColor()))
                .fontStyle(bold = mode == DialogueMode.SHOUT, italic = mode == DialogueMode.THOUGHT || mode == DialogueMode.MUTTER)
            if (mode == DialogueMode.WHISPER) {
                message = message.fontSize(9f * 0.85f)
            }
            Text(line.text(), modifier = message, revealed = revealed)
            if (choices.isNotEmpty()) {
                Column(modifier = Modifier.gap(1f).margin(0f, 4f, 0f, 0f)) {
                    choices.forEachIndexed { index, choice -> ChoiceRow(index, choice, style, theme) }
                }
            } else if (revealed >= line.text().length) {
                ContinueHint(style)
            }
        }
    }
}

@Composable
private fun ChoiceRow(index: Int, choice: ClientDialogueHud.Choice, style: DialogueStyle, theme: UiTheme) {
    val highlighted = index == ClientDialogueHud.highlight
    Row(
        modifier = Modifier
            .padding(6f, 2f)
            .gap(4f)
            .borderRadius(4f)
            .background(withAlpha(theme.colors.accent, if (highlighted) 0x55 else 0))
            .transition("background", theme.transitionMillis)
            .cursor(UiCursorShape.POINTER)
            .onHoverChange { if (it) ClientDialogueHud.highlight = index }
            .onClick { ClientDialogueHud.choose(index) },
    ) {
        Text("${index + 1}.", modifier = Modifier.foreground(opaque(style.speakerColor())).textWrap(false))
        Text(choice.text, modifier = Modifier.foreground(opaque(if (highlighted) style.selectedChoiceColor() else style.choiceColor())))
    }
}

/** The continue key's name, pulsing once the line is fully shown. */
@Composable
private fun ContinueHint(style: DialogueStyle) {
    var lit by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        // Counted in frames: the composition runs on an unconfined dispatcher, where delay() would resume off the client thread.
        val start = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            val next = ((now - start) / 600_000_000L) % 2L == 0L
            if (next != lit) lit = next
        }
    }
    Text(
        "${DialogueContinueKeyMapping.CONTINUE.translatedKeyMessage.string} >",
        modifier = Modifier
            .align(UiAlign.END, UiAlign.START)
            .foreground(withAlpha(style.choiceColor(), if (lit) 0xFF else 0x60))
            .transition("color", 250L)
            .textWrap(false),
    )
}

private fun choiceKey(key: Int, count: Int): Boolean {
    if (count == 0) {
        return false
    }
    when (key) {
        GLFW.GLFW_KEY_UP -> {
            ClientDialogueHud.highlight = (ClientDialogueHud.highlight - 1 + count) % count
            return true
        }
        GLFW.GLFW_KEY_DOWN -> {
            ClientDialogueHud.highlight = (ClientDialogueHud.highlight + 1) % count
            return true
        }
        GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
            ClientDialogueHud.choose(ClientDialogueHud.highlight)
            return true
        }
    }
    if (key in GLFW.GLFW_KEY_1..GLFW.GLFW_KEY_9 && key - GLFW.GLFW_KEY_1 < count) {
        ClientDialogueHud.choose(key - GLFW.GLFW_KEY_1)
        return true
    }
    return false
}

private fun anchorOf(layout: DialogueLayout): HudAlignment = when (layout.verticalAnchor()) {
    VerticalAnchor.TOP -> when (layout.horizontalAnchor()) {
        HorizontalAnchor.LEFT -> HudAlignment.TOP_LEFT
        HorizontalAnchor.CENTER -> HudAlignment.TOP_CENTER
        HorizontalAnchor.RIGHT -> HudAlignment.TOP_RIGHT
    }
    VerticalAnchor.CENTER -> when (layout.horizontalAnchor()) {
        HorizontalAnchor.LEFT -> HudAlignment.CENTER_LEFT
        HorizontalAnchor.CENTER -> HudAlignment.CENTER
        HorizontalAnchor.RIGHT -> HudAlignment.CENTER_RIGHT
    }
    VerticalAnchor.BOTTOM -> when (layout.horizontalAnchor()) {
        HorizontalAnchor.LEFT -> HudAlignment.BOTTOM_LEFT
        HorizontalAnchor.CENTER -> HudAlignment.BOTTOM_CENTER
        HorizontalAnchor.RIGHT -> HudAlignment.BOTTOM_RIGHT
    }
}

private fun horizontalOf(layout: DialogueLayout): UiAlign = when (layout.horizontalAnchor()) {
    HorizontalAnchor.LEFT -> UiAlign.START
    HorizontalAnchor.CENTER -> UiAlign.CENTER
    HorizontalAnchor.RIGHT -> UiAlign.END
}

/** Style colours carry alpha only sometimes; a colour with none is meant opaque. */
private fun opaque(color: Int): Int = if (color ushr 24 == 0) color or (0xFF shl 24) else color

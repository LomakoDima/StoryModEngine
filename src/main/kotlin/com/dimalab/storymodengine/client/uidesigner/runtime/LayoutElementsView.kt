package com.dimalab.storymodengine.client.uidesigner.runtime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Image
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.RichText
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiAnimationDirection
import com.dimalab.storymodengine.client.ui.UiAnimationSpec
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiImageFit
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.animation
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.backgroundGradient
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.imageFit
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.motion.UiEasing
import com.dimalab.storymodengine.client.ui.motion.UiKeyframes
import com.dimalab.storymodengine.client.ui.motion.keyframes
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.rotate
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textAlign
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.tint
import com.dimalab.storymodengine.client.ui.transition
import com.dimalab.storymodengine.client.ui.translate
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.uidesigner.model.ActionType
import com.dimalab.storymodengine.client.uidesigner.model.ElementLayer
import com.dimalab.storymodengine.client.uidesigner.model.ElementType
import com.dimalab.storymodengine.client.uidesigner.model.EnterAnimation
import com.dimalab.storymodengine.client.uidesigner.model.ImageFit
import com.dimalab.storymodengine.client.uidesigner.model.LayoutElement
import com.dimalab.storymodengine.client.uidesigner.model.LoopAnimation
import com.dimalab.storymodengine.client.uidesigner.model.TextAlign
import com.dimalab.storymodengine.client.uidesigner.model.UiLayouts
import kotlinx.coroutines.isActive

class LayoutViewport {
    var width by mutableStateOf(0f)
    var height by mutableStateOf(0f)
    var replay by mutableStateOf(0)
    var editing by mutableStateOf(false)
}

object LayoutLoops {
    private var registered = false

    fun ensure() {
        if (registered) return
        registered = true
        keyframes("sme_float") {
            at(0f) { translate(0f, -3f) }
            at(1f) { translate(0f, 3f) }
        }
        keyframes("sme_pulse") {
            at(0f) { scale(1f) }
            at(1f) { scale(1.06f) }
        }
        keyframes("sme_spin") {
            at(0f) { rotate(0f) }
            at(1f) { rotate(360f) }
        }
        keyframes("sme_sway") {
            at(0f) { rotate(-4f) }
            at(1f) { rotate(4f) }
        }
    }

    fun spec(loop: LoopAnimation, speed: Float): UiAnimationSpec? {
        ensure()
        val factor = speed.coerceIn(0.1f, 10f)
        val (name, millis, direction, easing) = when (loop) {
            LoopAnimation.NONE -> return null
            LoopAnimation.FLOAT -> Quad("sme_float", 1600L, UiAnimationDirection.ALTERNATE, UiEasing.EASE_IN_OUT)
            LoopAnimation.PULSE -> Quad("sme_pulse", 900L, UiAnimationDirection.ALTERNATE, UiEasing.EASE_IN_OUT)
            LoopAnimation.SPIN -> Quad("sme_spin", 4000L, UiAnimationDirection.NORMAL, UiEasing.LINEAR)
            LoopAnimation.SWAY -> Quad("sme_sway", 1400L, UiAnimationDirection.ALTERNATE, UiEasing.EASE_IN_OUT)
        }
        val keyframes = UiKeyframes.named(name) ?: return null
        return UiAnimationSpec(keyframes, (millis / factor).toLong().coerceAtLeast(50L), easing, 0L, UiAnimationSpec.INFINITE, direction)
    }

    private data class Quad(val name: String, val millis: Long, val direction: UiAnimationDirection, val easing: UiEasing)
}

@Composable
fun LayoutElementsView(layoutId: String, layer: ElementLayer?, viewport: LayoutViewport, onAction: (LayoutElement) -> Unit) {
    val revision = UiLayouts.revision
    val layout = remember(layoutId, revision) { UiLayouts.layout(layoutId) }
    val elements = layout?.elements?.filter { !it.hidden && (layer == null || it.layer == layer) } ?: emptyList()
    Box(mode = UiBoxMode.FREE, modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).inputTransparent(elements.none { it.action != ActionType.NONE })) {
        for (element in elements) {
            androidx.compose.runtime.key(element.id) {
                ElementView(element, viewport, onAction)
            }
        }
    }
}

fun elementLeft(element: LayoutElement, screenWidth: Float): Float = element.anchor.fx * screenWidth + element.x - element.anchor.fx * element.width

fun elementTop(element: LayoutElement, screenHeight: Float): Float = element.anchor.fy * screenHeight + element.y - element.anchor.fy * element.height

@Composable
private fun ElementView(element: LayoutElement, viewport: LayoutViewport, onAction: (LayoutElement) -> Unit) {
    var progress by remember { mutableStateOf(if (element.enter == EnterAnimation.NONE) 1f else 0f) }
    LaunchedEffect(element.id, element.enter, element.enterDelay, element.enterDuration, viewport.replay) {
        if (element.enter == EnterAnimation.NONE) {
            progress = 1f
            return@LaunchedEffect
        }
        progress = 0f
        val start = withFrameNanos { it }
        val delay = element.enterDelay.coerceAtLeast(0) * 1_000_000L
        val duration = element.enterDuration.coerceAtLeast(1) * 1_000_000L
        while (isActive && progress < 1f) {
            val now = withFrameNanos { it }
            val t = ((now - start - delay).toFloat() / duration).coerceIn(0f, 1f)
            progress = 1f - (1f - t) * (1f - t) * (1f - t)
        }
    }
    val p = progress
    val distance = 24f * (1f - p)
    val enterModifier = when (element.enter) {
        EnterAnimation.NONE -> Modifier
        EnterAnimation.FADE -> Modifier.opacity(p)
        EnterAnimation.SLIDE_UP -> Modifier.opacity(p).translate(0f, distance)
        EnterAnimation.SLIDE_DOWN -> Modifier.opacity(p).translate(0f, -distance)
        EnterAnimation.SLIDE_LEFT -> Modifier.opacity(p).translate(distance, 0f)
        EnterAnimation.SLIDE_RIGHT -> Modifier.opacity(p).translate(-distance, 0f)
        EnterAnimation.SCALE -> Modifier.opacity(p).scale(0.8f + 0.2f * p)
    }
    val left = elementLeft(element, viewport.width)
    val top = elementTop(element, viewport.height)
    val loop = LayoutLoops.spec(element.loop, element.loopSpeed)
    Box(
        mode = UiBoxMode.FREE,
        modifier = Modifier
            .position(left, top)
            .size(UiLength.Px(element.width), UiLength.Px(element.height))
            .then(enterModifier),
    ) {
        val loopModifier = if (loop != null) Modifier.animation(loop.keyframes, loop.durationMillis, loop.easing, 0L, loop.iterationCount, loop.direction) else Modifier
        val interactive = element.action != ActionType.NONE && !viewport.editing
        val base = Modifier
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .opacity(element.opacity)
            .then(loopModifier)
        when (element.type) {
            ElementType.PANEL, ElementType.BUTTON, ElementType.TEXT -> {
                val styled = base
                    .then(if (element.type == ElementType.TEXT && element.fill ushr 24 == 0) Modifier else Modifier.background(element.fill))
                    .then(element.gradient?.let { Modifier.backgroundGradient(element.fill, it, element.gradientAngle) } ?: Modifier)
                    .borderRadius(element.radius)
                    .then(if (element.borderWidth > 0f) Modifier.border(element.borderWidth, element.border, element.radius) else Modifier)
                    .then(
                        if (interactive) {
                            Modifier
                                .cursor(UiCursorShape.POINTER)
                                .transition("all", 120L)
                                .hovered { scale(element.hoverScale).background(element.hoverFill) }
                                .onClick { onAction(element) }
                        } else {
                            Modifier.inputTransparent()
                        },
                    )
                Box(modifier = styled.padding(4f, 2f)) {
                    if (element.text.isNotEmpty()) {
                        val alignment = when (element.align) {
                            TextAlign.LEFT -> UiAlign.START
                            TextAlign.CENTER -> UiAlign.CENTER
                            TextAlign.RIGHT -> UiAlign.END
                        }
                        RichText(
                            element.text,
                            modifier = Modifier
                                .width(UiLength.Percent(100f))
                                .align(alignment, UiAlign.CENTER)
                                .textAlign(alignment)
                                .fontSize(element.fontSize)
                                .foreground(element.textColor)
                                .then(if (element.font.isNotBlank()) Modifier.fontFamily(element.font) else Modifier)
                                .textWrap(true)
                                .inputTransparent(),
                        )
                    }
                }
            }
            ElementType.IMAGE -> {
                Image(
                    element.image,
                    modifier = base
                        .borderRadius(element.radius)
                        .tint(element.tint)
                        .imageFit(if (element.imageFit == ImageFit.COVER) UiImageFit.COVER else UiImageFit.FILL)
                        .then(if (interactive) Modifier.cursor(UiCursorShape.POINTER).transition("all", 120L).hovered { scale(element.hoverScale) }.onClick { onAction(element) } else Modifier.inputTransparent()),
                )
            }
        }
    }
}


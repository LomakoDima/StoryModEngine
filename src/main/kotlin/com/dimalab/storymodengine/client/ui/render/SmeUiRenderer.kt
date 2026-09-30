package com.dimalab.storymodengine.client.ui.render

import com.dimalab.storymodengine.client.entity.ClientNpcLookup
import com.dimalab.storymodengine.client.entity.ClientNpcPreviews
import com.dimalab.storymodengine.client.model.UiModelRenderContext
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.client.network.context.ClientLevelLookup
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiImageFit
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiRichEffectResult
import com.dimalab.storymodengine.client.ui.UiRichEffects
import com.dimalab.storymodengine.client.ui.input.SmeUiInputController
import com.dimalab.storymodengine.client.ui.layout.UiScrolling
import com.dimalab.storymodengine.client.ui.layout.UiTransforms
import com.dimalab.storymodengine.client.ui.UiRichUnit
import com.dimalab.storymodengine.client.ui.UiTextEffects
import com.dimalab.storymodengine.client.ui.text.font.UiFontFace
import com.dimalab.storymodengine.client.ui.text.font.UiFonts
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LightTexture
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.item.ItemStack
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.lwjgl.opengl.GL11
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin

object SmeUiRenderer {

    private const val TRANSPARENT = 0

    private const val VANILLA_SLOT = 16f

    private const val GLOW_LAYERS = 2
    private const val GLOW_SPREAD = 0.6f

    private const val GLITCH_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabdeghkmnpqsuvwxyz0123456789#$%&@"

    private const val RICH_FADE_NANOS = 120_000_000f
    private const val RICH_RISE = 2f

    private const val RICH_TIME_WRAP_NANOS = 3_600_000_000_000L

    private const val ENTITY_FIT = 0.92f

    private const val MARQUEE_SPEED = 30f
    private const val MARQUEE_PAUSE = 1f

    private const val ENTITY_DEPTH = 50.0

    private val layerStack = ArrayDeque<UiFramebuffer>()
    private val scissorStack = ArrayDeque<IntArray>()
    private const val SCISSOR_MAX_RADIUS = 6f

    private var screenMouseX = 0f
    private var screenMouseY = 0f

    fun render(graphics: GuiGraphics, root: UiNode, popups: List<UiNode>, mouseX: Float, mouseY: Float, hoveredNode: UiNode? = null) {
        UiFonts.pump()
        screenMouseX = mouseX
        screenMouseY = mouseY
        drawNode(graphics, root, mouseX, mouseY)
        for (popup in popups) {
            drawPopup(graphics, popup, mouseX, mouseY)
        }
        flushRects(graphics)
        drawItemTooltip(graphics, hoveredNode, mouseX, mouseY)
    }

    private fun drawItemTooltip(graphics: GuiGraphics, hoveredNode: UiNode?, mouseX: Float, mouseY: Float) {
        val node = hoveredNode ?: return
        if (node.type != UiNodeType.ITEM || !node.itemTooltip || node.itemStack.isEmpty) {
            return
        }
        graphics.renderTooltip(Minecraft.getInstance().font, node.itemStack, mouseX.toInt(), mouseY.toInt())
        graphics.flush()
    }

    private fun flushRects(graphics: GuiGraphics) {
        graphics.flush()
        UiStrokeBatch.draw()
        UiRectBatch.draw()
        UiTexturedBatch.draw()
    }

    private fun drawPopup(graphics: GuiGraphics, popup: UiNode, mouseX: Float, mouseY: Float) {
        drawNode(graphics, popup, mouseX, mouseY)
    }

    private fun drawNode(graphics: GuiGraphics, node: UiNode, mouseX: Float, mouseY: Float) {
        val rect = node.layoutRect
        if (rect.width <= 0f || rect.height <= 0f) {
            return
        }
        val style = node.style
        val poseStack = graphics.pose()
        val hasTransform = UiTransforms.hasTransform(style)
        if (hasTransform) {
            poseStack.pushPose()
            poseStack.last().pose().mul(UiTransforms.localPose(style, rect))
        }

        drawShadows(graphics, node, style, inset = false)
        if (style.backdropBlurRadius > 0f && UiBlur.isAvailable() && UiLayerCompositor.isAvailable()) {
            drawBackdrop(graphics, node, style)
        }
        if (needsLayer(node, style, poseStack.last().pose())) {
            renderThroughLayer(graphics, node, style, mouseX, mouseY)
        } else {
            renderDirect(graphics, node, style, mouseX, mouseY, clipWithScissor = true, fadeWithOpacity = true)
        }
        if (hasTransform) {
            poseStack.popPose()
        }
    }

    private fun wantsClip(node: UiNode, style: UiComputedStyle): Boolean =
        style.clip || style.scrollableVertical || style.scrollableHorizontal ||
            (node.type == UiNodeType.TEXT && clipsOverflow(node, style))

    private fun canScissor(style: UiComputedStyle, pose: Matrix4f): Boolean =
        style.borderRadius <= SCISSOR_MAX_RADIUS && abs(pose.m01()) < 1e-4f && abs(pose.m10()) < 1e-4f &&
            pose.m00() > 0f && pose.m11() > 0f

    private fun needsLayer(node: UiNode, style: UiComputedStyle, pose: Matrix4f?): Boolean {
        if (!UiLayerCompositor.isAvailable()) {
            return false
        }
        if (style.opacity < 1f && node.children.isNotEmpty()) {
            return true
        }
        if (style.opacity < 1f && (node.type == UiNodeType.ITEM || node.type == UiNodeType.ENTITY ||
                    (node.type == UiNodeType.RICH_TEXT && node.richUnits.any { it.icon != null }))) {
            return true
        }
        if (style.blurRadius > 0f && UiBlur.isAvailable()) {
            return true
        }
        if (!wantsClip(node, style)) {
            return false
        }
        return pose == null || !canScissor(style, pose)
    }

    private fun clipsOverflow(node: UiNode, style: UiComputedStyle): Boolean =
        (style.textOverflow == UiTextOverflow.CLIP || style.textOverflow == UiTextOverflow.MARQUEE || style.textOverflow == UiTextOverflow.MARQUEE_ON_HOVER) &&
            node.textNaturalWidth > node.layoutRect.width + 0.5f

    fun clipsChildren(node: UiNode): Boolean {
        val style = node.style
        if (UiLayerCompositor.isAvailable()) {
            return wantsClip(node, style) || needsLayer(node, style, null)
        }
        return style.clip || style.scrollableVertical || style.scrollableHorizontal
    }

    private fun drawBackdrop(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle) {
        val rect = node.layoutRect
        flushRects(graphics)

        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val pose = graphics.pose().last().pose()
        val extent = targetExtent(pose, rect.x, rect.y, rect.width, rect.height)

        val parentLayer = layerStack.lastOrNull()
        val mainTarget = Minecraft.getInstance().mainRenderTarget
        val targetWidth = parentLayer?.width ?: mainTarget.width
        val targetHeight = parentLayer?.height ?: mainTarget.height
        val sigmaPixels = style.backdropBlurRadius * guiScale
        val padding = ceil(sigmaPixels * 3f).toInt()
        val left = (floor(extent[0] * guiScale).toInt() - padding).coerceIn(0, targetWidth)
        val top = (floor(extent[1] * guiScale).toInt() - padding).coerceIn(0, targetHeight)
        val right = (ceil(extent[2] * guiScale).toInt() + padding).coerceIn(0, targetWidth)
        val bottom = (ceil(extent[3] * guiScale).toInt() + padding).coerceIn(0, targetHeight)
        if (right <= left || bottom <= top) {
            return
        }

        val blurred = UiBlur.blur(
            parentLayer?.framebufferId ?: mainTarget.frameBufferId,
            left, targetHeight - bottom, right - left, bottom - top, sigmaPixels,
        )
        if (parentLayer != null) {
            parentLayer.bind()
        } else {
            mainTarget.bindWrite(true)
        }

        UiLayerCompositor.drawCaptured(
            pose, rect.x, rect.y, rect.width, rect.height,
            blurred.textureId, style.opacity, style.borderRadius,
            UiLayerCompositor.CaptureRegion(left, top, right - left, bottom - top, guiScale),
            opaqueSource = parentLayer == null,
        )
        UiFramebufferPool.release(blurred)
    }

    private fun renderThroughLayer(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, mouseX: Float, mouseY: Float) {
        val rect = node.layoutRect
        flushRects(graphics)

        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val bleed = if (style.blurRadius > 0f && UiBlur.isAvailable()) ceil(style.blurRadius * 3f) else 0f
        val layerX = rect.x - bleed
        val layerY = rect.y - bleed
        val layerWidth = rect.width + bleed * 2f
        val layerHeight = rect.height + bleed * 2f
        val pixelWidth = ceil(layerWidth * guiScale).toInt().coerceAtLeast(1)
        val pixelHeight = ceil(layerHeight * guiScale).toInt().coerceAtLeast(1)
        com.dimalab.storymodengine.client.ui.UiFrameStats.layers++
        val layer = UiFramebufferPool.acquire(pixelWidth, pixelHeight)

        val poseStack = graphics.pose()
        val previousProjection = Matrix4f(RenderSystem.getProjectionMatrix())
        val previousSorting = RenderSystem.getVertexSorting()
        val parentLayer = layerStack.lastOrNull()

        val suspendedScissor = suspendScissor()
        layerStack.addLast(layer)
        layer.bindAndClear()
        RenderSystem.setProjectionMatrix(
            Matrix4f().setOrtho(0f, layerWidth, layerHeight, 0f, 1000f, 21000f),
            VertexSorting.ORTHOGRAPHIC_Z,
        )
        poseStack.pushPose()
        poseStack.last().pose().identity().translate(-layerX, -layerY, 0f)
        poseStack.last().normal().identity()

        renderDirect(graphics, node, style, mouseX, mouseY, clipWithScissor = false, fadeWithOpacity = false)

        flushRects(graphics)
        poseStack.popPose()
        layerStack.removeLast()

        val blurred = if (style.blurRadius > 0f && UiBlur.isAvailable()) {
            UiBlur.blur(layer.framebufferId, 0, 0, layer.width, layer.height, style.blurRadius * guiScale)
        } else {
            null
        }

        RenderSystem.setProjectionMatrix(previousProjection, previousSorting)
        if (parentLayer != null) {
            parentLayer.bind()
        } else {
            Minecraft.getInstance().mainRenderTarget.bindWrite(true)
        }
        resumeScissor(suspendedScissor)

        UiLayerCompositor.draw(
            poseStack.last().pose(), layerX, layerY, layerWidth, layerHeight,
            (blurred ?: layer).textureId, style.opacity, style.borderRadius + bleed,
        )
        blurred?.let(UiFramebufferPool::release)
        UiFramebufferPool.release(layer)
    }

    private fun renderDirect(
        graphics: GuiGraphics,
        node: UiNode,
        style: UiComputedStyle,
        mouseX: Float,
        mouseY: Float,
        clipWithScissor: Boolean,
        fadeWithOpacity: Boolean,
    ) {
        val rect = node.layoutRect
        val poseStack = graphics.pose()
        drawBackground(graphics, rect.x, rect.y, rect.width, rect.height, style, fadeWithOpacity)
        drawShadows(graphics, node, style, inset = true, fadeWithOpacity = fadeWithOpacity)
        val needsScissor = clipWithScissor && wantsClip(node, style)
        val scissorBeforeContent = needsScissor && node.type == UiNodeType.TEXT
        if (scissorBeforeContent) {
            pushScissor(graphics, rect)
        }
        drawContent(graphics, node, rect.x.toInt(), rect.y.toInt(), (rect.x + rect.width).toInt(), (rect.y + rect.height).toInt(), mouseX, mouseY, style, fadeWithOpacity)
        if (needsScissor && !scissorBeforeContent) {
            pushScissor(graphics, rect)
        }
        val scrollX = if (style.scrollableHorizontal) -node.scrollOffsetX else 0f
        val scrollY = if (style.scrollableVertical) -node.scrollOffsetY else 0f
        if (scrollX != 0f || scrollY != 0f) {
            poseStack.pushPose()
            poseStack.translate(scrollX.toDouble(), scrollY.toDouble(), 0.0)
        }
        for (child in node.children) {
            if (child.type == UiNodeType.POPUP) {
                continue
            }
            drawNode(graphics, child, mouseX - scrollX, mouseY - scrollY)
        }
        if (scrollX != 0f || scrollY != 0f) {
            poseStack.popPose()
        }
        if (style.scrollableVertical || style.scrollableHorizontal) {
            drawScrollbars(graphics, node, style, fadeWithOpacity)
        }
        if (needsScissor) {
            popScissor(graphics)
        }
    }

    private fun drawShadows(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, inset: Boolean, fadeWithOpacity: Boolean = true) {
        val shadows = style.shadows
        if (shadows.isEmpty() || !UiRectBatch.isAvailable()) {
            return
        }
        val rect = node.layoutRect
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        val pose = graphics.pose().last().pose()
        for (index in shadows.indices.reversed()) {
            val shadow = shadows[index]
            if (shadow.inset != inset || shadow.color ushr 24 == 0) {
                continue
            }
            UiRectBatch.appendShadow(
                pose, rect.x, rect.y, rect.width, rect.height, style.borderRadius,
                shadow.offsetX, shadow.offsetY, shadow.blur, shadow.spread, applyOpacity(shadow.color, opacity), inset,
            )
        }
    }

    private fun drawBackground(
        graphics: GuiGraphics,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        style: UiComputedStyle,
        fadeWithOpacity: Boolean,
    ) {
        val fill = style.backgroundColor
        val borderColor = style.borderColor
        val hasBorder = borderColor != null && style.borderWidth > 0f
        if (fill == null && !hasBorder) {
            return
        }
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        val gradientEnd = style.backgroundGradientColor
        val angleRadians = Math.toRadians(style.backgroundGradientAngle.toDouble())
        fillRect(
            graphics = graphics,
            x = x,
            y = y,
            width = width,
            height = height,
            fillColor = if (fill != null) applyOpacity(fill, opacity) else TRANSPARENT,
            borderColor = if (hasBorder) applyOpacity(borderColor!!, opacity) else TRANSPARENT,
            borderWidth = if (hasBorder) style.borderWidth else 0f,
            cornerRadius = style.borderRadius,
            gradientColor = if (gradientEnd != null) applyOpacity(gradientEnd, opacity) else TRANSPARENT,
            gradientDirX = if (gradientEnd != null) cos(angleRadians).toFloat() else 0f,
            gradientDirY = if (gradientEnd != null) sin(angleRadians).toFloat() else 0f,
        )
    }

    private fun fillRect(
        graphics: GuiGraphics,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        fillColor: Int,
        borderColor: Int = TRANSPARENT,
        borderWidth: Float = 0f,
        cornerRadius: Float = 0f,
        gradientColor: Int = TRANSPARENT,
        gradientDirX: Float = 0f,
        gradientDirY: Float = 0f,
    ) {
        if (!UiRectBatch.isAvailable()) {
            val x0 = x.toInt()
            val y0 = y.toInt()
            val x1 = (x + width).toInt()
            val y1 = (y + height).toInt()
            if (fillColor ushr 24 != 0) {
                graphics.fill(x0, y0, x1, y1, fillColor)
            }
            if (borderWidth > 0f && borderColor ushr 24 != 0) {
                graphics.renderOutline(x0, y0, x1 - x0, y1 - y0, borderColor)
            }
            return
        }
        UiRectBatch.append(
            graphics.pose().last().pose(),
            x, y, width, height,
            fillColor, borderColor, borderWidth, cornerRadius,
            gradientColor, gradientDirX, gradientDirY,
        )
    }

    private fun drawContent(
        graphics: GuiGraphics, node: UiNode, x0: Int, y0: Int, x1: Int, y1: Int,
        mouseX: Float, mouseY: Float, style: UiComputedStyle, fadeWithOpacity: Boolean,
    ) {
        val font = Minecraft.getInstance().font
        when (node.type) {
            UiNodeType.TEXT -> {
                drawTextGlow(graphics, node, style, fadeWithOpacity)
                drawText(graphics, node, style, fadeWithOpacity)
            }
            UiNodeType.RICH_TEXT -> {
                drawTextGlow(graphics, node, style, fadeWithOpacity)
                drawRichText(graphics, node, style, fadeWithOpacity)
            }
            UiNodeType.IMAGE -> drawImage(graphics, node, style, fadeWithOpacity)
            UiNodeType.ITEM -> drawItem(graphics, node, style)
            UiNodeType.ENTITY -> drawEntity(graphics, node, style)
            UiNodeType.TEXT_EDIT -> drawTextEdit(graphics, node, style, fadeWithOpacity)
            UiNodeType.CANVAS -> drawCanvas(graphics, node, style, fadeWithOpacity)
            UiNodeType.LAYOUT, UiNodeType.POPUP -> Unit
        }
    }

    private fun drawText(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean, glowOnly: Boolean = false) {
        val ranges = node.textLineRanges
        if (ranges.isEmpty()) {
            return
        }
        val glow = style.textEffects
        val baseColor = if (glowOnly) glow?.glowColor ?: return else (style.foregroundColor ?: 0xFFFFFF) or (0xFF shl 24)
        val color = applyOpacity(baseColor, if (fadeWithOpacity) style.opacity else 1f)
        val drawnEffects = if (glowOnly) glowSource(glow) else style.textEffects
        if (color ushr 24 < 4) {
            return
        }
        val face = node.textFace
        val scale = textScale(style)
        val text = node.textValue

        val rect = node.layoutRect
        val contentLeft = rect.x + style.paddingLeft
        val contentTop = rect.y + style.paddingTop
        val contentWidth = (rect.width - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val lineHeight = face.lineHeight * scale
        val pose = graphics.pose().last().pose()

        val revealed = node.textRevealed
        val overflowing = !style.textWrap && node.textNaturalWidth > rect.width + 0.5f
        if (overflowing && revealed == null && style.textOverflow != UiTextOverflow.CLIP && style.textOverflow != UiTextOverflow.VISIBLE) {
            val start = ranges[0]
            val end = ranges[1]
            if (style.textOverflow == UiTextOverflow.ELLIPSIS) {
                val ellipsis = "\u2026"
                val key = (contentWidth * 64f).toLong() * 31L + (scale * 1024f).toLong()
                if (node.ellipsisKey != key) {
                    val available = contentWidth / scale - face.width(ellipsis, 0, ellipsis.length)
                    node.ellipsisCut = start + face.indexAtWidth(text.substring(start, end), available.coerceAtLeast(0f))
                    node.ellipsisKey = key
                }
                val cut = node.ellipsisCut
                face.draw(pose, text, start, cut, contentLeft, contentTop, scale, color, drawnEffects)
                val cutWidth = face.width(text, start, cut) * scale
                face.draw(pose, ellipsis, 0, ellipsis.length, contentLeft + cutWidth, contentTop, scale, color, drawnEffects)
                return
            }
            val now = System.nanoTime()
            val active = style.textOverflow == UiTextOverflow.MARQUEE || node.hovered || node.parent?.hovered == true
            if (!active) {
                node.marqueeStartNanos = 0L
            } else if (node.marqueeStartNanos == 0L) {
                node.marqueeStartNanos = now
            }
            val travel = node.textNaturalWidth - rect.width
            val offset = if (!active) 0f else marqueeOffset((now - node.marqueeStartNanos) / 1_000_000_000f, travel)
            face.draw(pose, text, start, end, contentLeft - offset, contentTop, scale, color, drawnEffects)
            return
        }
        for (index in 0 until ranges.size / 2) {
            val start = ranges[index * 2]
            val end = ranges[index * 2 + 1]
            val lineWidth = face.width(text, start, end) * scale
            val lineX = when (style.textAlign) {
                UiAlign.CENTER -> contentLeft + (contentWidth - lineWidth) / 2f
                UiAlign.END -> contentLeft + contentWidth - lineWidth
                else -> contentLeft
            }
            val lineY = contentTop + index * lineHeight
            var drawEnd = end
            if (revealed != null) {
                if (revealed <= start) {
                    break
                }
                drawEnd = min(end, revealed)
            }
            face.draw(pose, text, start, drawEnd, lineX, lineY, scale, color, drawnEffects)
        }
    }

    private fun drawRichText(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean, glowOnly: Boolean = false) {
        val layout = node.richLayout ?: return
        val units = layout.units
        val baseColor = (style.foregroundColor ?: 0xFFFFFF) or (0xFF shl 24)
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        val scale = textScale(style)
        val rect = node.layoutRect
        val contentLeft = rect.x + style.paddingLeft
        val contentTop = rect.y + style.paddingTop
        val contentWidth = (rect.width - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val lineHeight = UiFontFace.LINE_HEIGHT
        val baselineOffset = UiFonts.face(style.fontFamily, style.fontBold, style.fontItalic).ascent
        val typewriter = node.richTypewriter
        val revealed = typewriter?.revealed ?: Int.MAX_VALUE
        val now = System.nanoTime()
        val seconds = (now % RICH_TIME_WRAP_NANOS) / 1_000_000_000f
        val effect = richEffect
        val run = StringBuilder()
        val pose = graphics.pose().last().pose()

        for ((lineIndex, line) in layout.lines.withIndex()) {
            val lineX = when (style.textAlign) {
                UiAlign.CENTER -> contentLeft + (contentWidth - line.width * scale) / 2f
                UiAlign.END -> contentLeft + contentWidth - line.width * scale
                else -> contentLeft
            }
            val lineY = contentTop + lineIndex * lineHeight * scale
            val baseline = lineY + baselineOffset * scale

            var runStart = -1
            var runUnit: UiRichUnit? = null
            var runColor = 0
            fun flushRun() {
                val first = runUnit
                if (runStart >= 0 && first != null && run.isNotEmpty()) {
                    val x = lineX + line.xs[runStart] * scale
                    drawRichGlyphs(graphics, pose, first, run.toString(), x, baseline, scale, runColor, glowOnly)
                }
                run.setLength(0)
                runStart = -1
                runUnit = null
            }

            var stop = false
            for (k in line.units.indices) {
                val unit = units[line.units[k]]
                if (unit.index >= revealed) {
                    stop = true
                    break
                }
                val appear = if (typewriter == null) 1f else ((now - typewriter.revealNanos(unit.index)) / RICH_FADE_NANOS).coerceIn(0f, 1f)
                val unitGlow = unit.textEffects?.glowColor
                if (glowOnly && (unitGlow == null || unitGlow ushr 24 < 4 || (unit.textEffects?.glowRadius ?: 0f) <= 0f || unit.icon != null)) {
                    flushRun()
                    continue
                }
                val unitColor = if (glowOnly) unitGlow!! else unit.color ?: baseColor
                if (unit.isStatic && appear >= 1f) {
                    val color = applyOpacity(unitColor, opacity)
                    val current = runUnit
                    if (current != null && (unit.face !== current.face || unit.style != current.style || color != runColor || unit.textEffects != current.textEffects)) {
                        flushRun()
                    }
                    if (runStart < 0) {
                        runStart = k
                        runUnit = unit
                        runColor = color
                    }
                    run.appendCodePoint(unit.codePoint)
                    continue
                }
                flushRun()
                val eased = 1f - (1f - appear) * (1f - appear)
                UiRichEffects.evaluate(unit, seconds, unitColor, effect)
                val x = lineX + (line.xs[k] + effect.dx) * scale
                val lift = (effect.dy + (1f - eased) * RICH_RISE) * scale
                val color = applyOpacity(if (glowOnly) unitColor else effect.color ?: unitColor, opacity * effect.alpha * eased)
                val icon = unit.icon
                if (icon != null) {
                    if (!icon.isEmpty) {
                        drawInlineItem(graphics, icon, x, lineY + lift, lineHeight * scale, 0.6f + 0.4f * eased)
                    } else {
                        drawRichGlyphs(graphics, pose, unit, "?", x, baseline + lift, scale, color, glowOnly)
                    }
                    continue
                }
                val codePoint = if (unit.style.isObfuscated && !unit.face.isVanilla) {
                    GLITCH_LETTERS[((now / 50_000_000L + unit.index * 7919L) % GLITCH_LETTERS.length).toInt()].code
                } else {
                    unit.codePoint
                }
                drawRichGlyphs(graphics, pose, unit, String(Character.toChars(codePoint)), x, baseline + lift, scale, color, glowOnly)
            }
            flushRun()
            if (stop) {
                break
            }
        }
    }

    private val richEffect = UiRichEffectResult()

    private fun drawRichGlyphs(
        graphics: GuiGraphics, pose: Matrix4f, unit: UiRichUnit, text: String, x: Float, baseline: Float, scale: Float, color: Int,
        glowOnly: Boolean = false,
    ) {
        if (color ushr 24 < 4) {
            return
        }
        val face = unit.face
        val top = baseline - face.ascent * scale
        if (glowOnly) {
            face.draw(pose, text, 0, text.length, x, top, scale, color, glowSource(unit.textEffects))
            return
        }
        if (!face.isVanilla) {
            face.draw(pose, text, 0, text.length, x, top, scale, color, unit.textEffects)
            if (unit.style.isUnderlined || unit.style.isStrikethrough) {
                val width = face.width(text) * scale
                if (unit.style.isUnderlined) fillRect(graphics, x, baseline + scale, width, 0.75f * scale, color)
                if (unit.style.isStrikethrough) fillRect(graphics, x, baseline - 3f * scale, width, 0.75f * scale, color)
            }
            return
        }
        val font = Minecraft.getInstance().font
        val sequence = FormattedCharSequence.forward(text, unit.style)
        val target = if (UiTexturedBatch.isAvailable()) UiTextCapture else Minecraft.getInstance().renderBuffers().bufferSource()
        val shadow = unit.textEffects?.shadowColor
        if (shadow != null && shadow ushr 24 >= 4) {
            val effects = unit.textEffects
            val matrix = Matrix4f(pose).translate(x + effects.shadowX, top + effects.shadowY, 0f).scale(scale, scale, 1f)
            font.drawInBatch(sequence, 0f, 0f, withShadowAlpha(shadow, color), false, matrix, target, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT)
        }
        val matrix = Matrix4f(pose).translate(x, top, 0f).scale(scale, scale, 1f)
        font.drawInBatch(sequence, 0f, 0f, color, false, matrix, target, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT)
    }

    private fun drawTextGlow(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean) {
        val radius = when (node.type) {
            UiNodeType.TEXT -> style.textEffects?.takeIf { (it.glowColor ?: 0) ushr 24 >= 4 }?.glowRadius ?: 0f
            else -> node.richUnits.maxOfOrNull { unit ->
                unit.textEffects?.takeIf { (it.glowColor ?: 0) ushr 24 >= 4 && unit.icon == null }?.glowRadius ?: 0f
            } ?: 0f
        }
        if (radius <= 0f || !UiBlur.isAvailable() || !UiLayerCompositor.isAvailable()) {
            return
        }
        val rect = node.layoutRect
        flushRects(graphics)

        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val sigma = radius / 2f
        val bleed = ceil(sigma * 3f + 1f)
        val layerX = rect.x - bleed
        val layerY = rect.y - bleed
        val layerWidth = rect.width + bleed * 2f
        val layerHeight = rect.height + bleed * 2f
        com.dimalab.storymodengine.client.ui.UiFrameStats.layers++
        val layer = UiFramebufferPool.acquire(ceil(layerWidth * guiScale).toInt().coerceAtLeast(1), ceil(layerHeight * guiScale).toInt().coerceAtLeast(1))

        val poseStack = graphics.pose()
        val previousProjection = Matrix4f(RenderSystem.getProjectionMatrix())
        val previousSorting = RenderSystem.getVertexSorting()
        val parentLayer = layerStack.lastOrNull()
        val suspendedScissor = suspendScissor()
        layerStack.addLast(layer)
        layer.bindAndClear()
        RenderSystem.setProjectionMatrix(Matrix4f().setOrtho(0f, layerWidth, layerHeight, 0f, 1000f, 21000f), VertexSorting.ORTHOGRAPHIC_Z)
        poseStack.pushPose()
        poseStack.last().pose().identity().translate(-layerX, -layerY, 0f)
        poseStack.last().normal().identity()
        if (node.type == UiNodeType.TEXT) {
            drawText(graphics, node, style, fadeWithOpacity = false, glowOnly = true)
        } else {
            drawRichText(graphics, node, style, fadeWithOpacity = false, glowOnly = true)
        }
        flushRects(graphics)
        poseStack.popPose()
        layerStack.removeLast()

        val blurred = UiBlur.blur(layer.framebufferId, 0, 0, layer.width, layer.height, sigma * guiScale)
        RenderSystem.setProjectionMatrix(previousProjection, previousSorting)
        if (parentLayer != null) {
            parentLayer.bind()
        } else {
            Minecraft.getInstance().mainRenderTarget.bindWrite(true)
        }
        resumeScissor(suspendedScissor)
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        repeat(GLOW_LAYERS) {
            UiLayerCompositor.draw(poseStack.last().pose(), layerX, layerY, layerWidth, layerHeight, blurred.textureId, opacity, bleed)
        }
        UiFramebufferPool.release(blurred)
        UiFramebufferPool.release(layer)
    }

    private fun glowSource(effects: UiTextEffects?): UiTextEffects? {
        val color = effects?.glowColor ?: return null
        return UiTextEffects(outlineWidth = GLOW_SPREAD, outlineColor = color)
    }

    private fun withShadowAlpha(shadow: Int, color: Int): Int {
        val alpha = ((shadow ushr 24) and 0xFF) * ((color ushr 24) and 0xFF) / 255
        return (shadow and 0x00FFFFFF) or (alpha shl 24)
    }

    private fun drawInlineItem(graphics: GuiGraphics, stack: ItemStack, x: Float, y: Float, size: Float, grow: Float) {
        val drawn = size * grow
        val box = UiRect(x + (size - drawn) / 2f, y + (size - drawn) / 2f, drawn, drawn)
        flushRects(graphics)
        clearDepthUnder(graphics, box)
        val pose = graphics.pose()
        pose.pushPose()
        pose.translate(box.x.toDouble(), box.y.toDouble(), 0.0)
        val itemScale = drawn / VANILLA_SLOT
        pose.scale(itemScale, itemScale, itemScale)
        graphics.renderItem(stack, 0, 0)
        graphics.flush()
        pose.popPose()
    }

    private fun textScale(style: UiComputedStyle): Float {
        val requested = style.fontSize ?: return 1f
        return (requested / UiFontFace.LINE_HEIGHT).coerceAtLeast(0.01f)
    }

    private fun drawImage(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean) {
        val texture = UiImageTextures.resolve(node.imageSource) ?: return
        val rect = node.layoutRect
        val boxX = rect.x + style.paddingLeft
        val boxY = rect.y + style.paddingTop
        val boxWidth = (rect.width - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val boxHeight = (rect.height - style.paddingTop - style.paddingBottom).coerceAtLeast(0f)
        if (boxWidth <= 0f || boxHeight <= 0f) {
            return
        }
        val textureWidth = texture.width.toFloat()
        val textureHeight = texture.height.toFloat()

        var drawX = boxX
        var drawY = boxY
        var drawWidth = boxWidth
        var drawHeight = boxHeight
        var u0 = 0f
        var v0 = 0f
        var u1 = 1f
        var v1 = 1f
        when (style.imageFit) {
            UiImageFit.FILL -> Unit
            UiImageFit.CONTAIN -> {
                val scale = min(boxWidth / textureWidth, boxHeight / textureHeight)
                drawWidth = textureWidth * scale
                drawHeight = textureHeight * scale
                drawX = boxX + (boxWidth - drawWidth) / 2f
                drawY = boxY + (boxHeight - drawHeight) / 2f
            }
            UiImageFit.COVER -> {
                val scale = max(boxWidth / textureWidth, boxHeight / textureHeight)
                val visibleU = boxWidth / (textureWidth * scale)
                val visibleV = boxHeight / (textureHeight * scale)
                u0 = (1f - visibleU) / 2f
                u1 = u0 + visibleU
                v0 = (1f - visibleV) / 2f
                v1 = v0 + visibleV
            }
        }

        val tint = style.tint?.let { if (it ushr 24 == 0) it or (0xFF shl 24) else it } ?: 0xFFFFFFFF.toInt()
        val color = applyOpacity(tint, if (fadeWithOpacity) style.opacity else 1f)

        if (!UiTexturedBatch.isAvailable()) {
            flushRects(graphics)
            graphics.blit(
                texture.location, drawX.toInt(), drawY.toInt(), drawWidth.toInt(), drawHeight.toInt(),
                u0 * textureWidth, v0 * textureHeight,
                ((u1 - u0) * textureWidth).toInt(), ((v1 - v0) * textureHeight).toInt(),
                texture.width, texture.height,
            )
            return
        }
        UiTexturedBatch.image(
            graphics.pose().last().pose(), texture.textureId,
            drawX, drawY, drawWidth, drawHeight,
            u0, v0, u1, v1,
            color,
            rect.x, rect.y, rect.width, rect.height, style.borderRadius,
        )
    }

    private fun marqueeOffset(seconds: Float, travel: Float): Float {
        if (travel <= 0f) return 0f
        val scroll = travel / MARQUEE_SPEED
        val cycle = MARQUEE_PAUSE * 2f + scroll
        val t = seconds % cycle
        return when {
            t < MARQUEE_PAUSE -> 0f
            t < MARQUEE_PAUSE + scroll -> (t - MARQUEE_PAUSE) * MARQUEE_SPEED
            else -> travel
        }
    }

    private val canvas = UiCanvas()

    private fun drawCanvas(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean) {
        val draw = node.canvasDraw ?: return
        val box = contentBox(node, style) ?: return
        val now = System.nanoTime()
        val delta = if (node.canvasLastNanos == 0L) 0f else ((now - node.canvasLastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
        node.canvasLastNanos = now
        val local = UiTransforms.toLocal(node, screenMouseX, screenMouseY)
        canvas.graphics = graphics
        canvas.flush = { flushRects(graphics) }
        canvas.originX = box.x
        canvas.originY = box.y
        canvas.width = box.width
        canvas.height = box.height
        canvas.opacity = if (fadeWithOpacity) style.opacity else 1f
        canvas.frameNanos = now
        canvas.deltaSeconds = delta
        canvas.pointerX = (local?.x ?: -1e6f) - box.x
        canvas.pointerY = (local?.y ?: -1e6f) - box.y
        canvas.hovered = node.hovered
        canvas.scene3DHook = { x, y, w, h, render -> drawScene3D(graphics, UiRect(x, y, w, h), render) }
        canvas.draw()
    }

    private fun drawScene3D(graphics: GuiGraphics, box: UiRect, render: (Int, Int) -> Unit) {
        flushRects(graphics)
        val extent = targetExtent(graphics.pose().last().pose(), box.x, box.y, box.width, box.height)
        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val parentLayer = layerStack.lastOrNull()
        val mainTarget = Minecraft.getInstance().mainRenderTarget
        val targetWidth = parentLayer?.width ?: mainTarget.width
        val targetHeight = parentLayer?.height ?: mainTarget.height
        val left = floor(extent[0] * guiScale).toInt()
        val top = floor(extent[1] * guiScale).toInt()
        val right = ceil(extent[2] * guiScale).toInt()
        val bottom = ceil(extent[3] * guiScale).toInt()
        val width = right - left
        val height = bottom - top
        if (width <= 0 || height <= 0) return
        var clip = intArrayOf(left.coerceIn(0, targetWidth), top.coerceIn(0, targetHeight), right.coerceIn(0, targetWidth), bottom.coerceIn(0, targetHeight))
        scissorStack.lastOrNull()?.let { outer ->
            clip = intArrayOf(maxOf(clip[0], outer[0]), maxOf(clip[1], outer[1]), minOf(clip[2], outer[2]), minOf(clip[3], outer[3]))
        }
        if (clip[2] <= clip[0] || clip[3] <= clip[1]) return
        val scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        val previousBox = IntArray(4)
        if (scissorWasEnabled) GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, previousBox)
        val depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
        GlStateManager._enableScissorTest()
        GlStateManager._scissorBox(clip[0], targetHeight - clip[3], clip[2] - clip[0], clip[3] - clip[1])
        GlStateManager._depthMask(true)
        GlStateManager._clearDepth(1.0)
        GlStateManager._clear(GL11.GL_DEPTH_BUFFER_BIT, false)
        RenderSystem.viewport(left, targetHeight - bottom, width, height)
        RenderSystem.backupProjectionMatrix()
        val modelView = RenderSystem.getModelViewStack()
        modelView.pushPose()
        modelView.setIdentity()
        RenderSystem.applyModelViewMatrix()
        val fogStart = RenderSystem.getShaderFogStart()
        val fogEnd = RenderSystem.getShaderFogEnd()
        RenderSystem.setShaderFogStart(Float.MAX_VALUE)
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE)
        try {
            RenderSystem.enableDepthTest()
            render(width, height)
        } finally {
            RenderSystem.setShaderFogStart(fogStart)
            RenderSystem.setShaderFogEnd(fogEnd)
            modelView.popPose()
            RenderSystem.applyModelViewMatrix()
            RenderSystem.restoreProjectionMatrix()
            RenderSystem.viewport(0, 0, targetWidth, targetHeight)
            if (depthWasEnabled) RenderSystem.enableDepthTest() else RenderSystem.disableDepthTest()
            RenderSystem.enableBlend()
            RenderSystem.defaultBlendFunc()
            RenderSystem.enableCull()
            if (scissorWasEnabled) {
                GlStateManager._scissorBox(previousBox[0], previousBox[1], previousBox[2], previousBox[3])
            } else {
                GlStateManager._disableScissorTest()
            }
            Lighting.setupFor3DItems()
        }
    }

    private fun contentBox(node: UiNode, style: UiComputedStyle): UiRect? {
        val rect = node.layoutRect
        val width = rect.width - style.paddingLeft - style.paddingRight
        val height = rect.height - style.paddingTop - style.paddingBottom
        if (width <= 0f || height <= 0f) {
            return null
        }
        return UiRect(rect.x + style.paddingLeft, rect.y + style.paddingTop, width, height)
    }

    private fun drawItem(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle) {
        val stack = node.itemStack
        if (stack.isEmpty) {
            return
        }
        val box = contentBox(node, style) ?: return
        if (clippedOut(graphics, box)) {
            return
        }
        flushRects(graphics)
        clearDepthUnder(graphics, box)
        val pose = graphics.pose()
        pose.pushPose()
        pose.translate(box.x.toDouble(), box.y.toDouble(), 0.0)
        val scaleX = box.width / VANILLA_SLOT
        val scaleY = box.height / VANILLA_SLOT
        pose.scale(scaleX, scaleY, min(scaleX, scaleY))
        graphics.renderItem(stack, 0, 0)
        if (node.itemDecorations) {
            graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0)
        }
        graphics.flush()
        pose.popPose()
    }

    private fun drawEntity(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle) {
        com.dimalab.storymodengine.client.ui.UiFrameStats.entities++
        val entity = resolveEntity(node) ?: return
        val box = contentBox(node, style) ?: return
        var fitWidth = entity.bbWidth
        var fitHeight = entity.bbHeight
        if (entity is com.dimalab.storymodengine.common.entity.custom.ModelEntity) {
            val bounds = com.dimalab.storymodengine.common.model.physics.ModelPhysics.bounds(entity.modelName())
            if (!bounds.isEmpty) {
                val modelScale = entity.modelScale()
                fitWidth = kotlin.math.hypot(bounds.sizeX() * modelScale.x, bounds.sizeZ() * modelScale.z)
                fitHeight = bounds.sizeY() * modelScale.y
            }
        }
        if (fitWidth <= 0f || fitHeight <= 0f) {
            return
        }
        val scale = min(box.width / fitWidth, box.height / fitHeight) * ENTITY_FIT
        val footX = box.x + box.width / 2f
        val footY = box.y + box.height

        val (bodyYaw, headYaw, headPitch, viewPitch) = when (val rotation = node.entityRotation) {
            UiEntityRotation.FollowMouse -> {
                val eyeY = footY - entity.eyeHeight * scale
                val local = UiTransforms.toLocal(node, screenMouseX, screenMouseY)
                val turn = atan((footX - (local?.x ?: footX)) / 40f)
                val tilt = atan((eyeY - (local?.y ?: eyeY)) / 40f)
                floatArrayOf(180f + turn * 20f, 180f + turn * 40f, -tilt * 20f, tilt * 20f)
            }
            is UiEntityRotation.Fixed -> floatArrayOf(180f + rotation.yaw, 180f + rotation.yaw, 0f, rotation.pitch)
            is UiEntityRotation.Drag -> floatArrayOf(180f + node.entityYaw, 180f + node.entityYaw, 0f, node.entityPitch)
        }

        flushRects(graphics)
        clearDepthUnder(graphics, box)
        val pose = graphics.pose()
        pose.pushPose()
        pose.translate(footX.toDouble(), footY.toDouble(), ENTITY_DEPTH)
        pose.mulPoseMatrix(Matrix4f().scaling(scale, scale, -scale))
        val tilt = Quaternionf().rotateX(Math.toRadians(viewPitch.toDouble()).toFloat())
        pose.mulPose(Quaternionf().rotateZ(Math.PI.toFloat()).mul(tilt))
        Lighting.setupForEntityInInventory()
        val dispatcher = Minecraft.getInstance().entityRenderDispatcher
        dispatcher.overrideCameraOrientation(tilt.conjugate())
        dispatcher.setRenderShadow(false)
        val partialTick = if (ClientNpcPreviews.isPreview(entity)) ClientNpcPreviews.partialTick(entity) else Minecraft.getInstance().frameTime
        val clip = node.entityClip
        val clipMode = node.entityClipMode
        withRotation(entity, bodyYaw, headYaw, headPitch) {
            withoutNameTag(entity) {
                UiModelRenderContext.run(node, clip, clipMode) {
                    RenderSystem.runAsFancy {
                        dispatcher.render(entity, 0.0, 0.0, 0.0, 0f, partialTick, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT)
                    }
                    graphics.flush()
                    InstanceFlush.flushPending()
                }
            }
        }
        dispatcher.setRenderShadow(true)
        pose.popPose()
        Lighting.setupFor3DItems()
    }

    private fun resolveEntity(node: UiNode): Entity? {
        node.entity?.let { return it }
        node.entityNetworkId?.let { id -> return ClientLevelLookup.get()?.getEntity(id) }
        val name = node.npcName ?: return null
        return ClientNpcLookup.find(name) ?: ClientNpcPreviews.get(name)
    }

    private inline fun withoutNameTag(entity: Entity, draw: () -> Unit) {
        val visible = entity.isCustomNameVisible
        if (visible) {
            entity.isCustomNameVisible = false
        }
        try {
            draw()
        } finally {
            if (visible) {
                entity.isCustomNameVisible = true
            }
        }
    }

    private inline fun withRotation(entity: Entity, bodyYaw: Float, headYaw: Float, headPitch: Float, draw: () -> Unit) {
        val yRot = entity.yRot
        val yRotO = entity.yRotO
        val xRot = entity.xRot
        val xRotO = entity.xRotO
        val living = entity as? LivingEntity
        val bodyRot = living?.yBodyRot ?: 0f
        val bodyRotO = living?.yBodyRotO ?: 0f
        val headRot = living?.yHeadRot ?: 0f
        val headRotO = living?.yHeadRotO ?: 0f
        try {
            entity.yRot = headYaw
            entity.yRotO = headYaw
            entity.xRot = headPitch
            entity.xRotO = headPitch
            if (living != null) {
                living.yBodyRot = bodyYaw
                living.yBodyRotO = bodyYaw
                living.yHeadRot = headYaw
                living.yHeadRotO = headYaw
            }
            draw()
        } finally {
            entity.yRot = yRot
            entity.yRotO = yRotO
            entity.xRot = xRot
            entity.xRotO = xRotO
            if (living != null) {
                living.yBodyRot = bodyRot
                living.yBodyRotO = bodyRotO
                living.yHeadRot = headRot
                living.yHeadRotO = headRotO
            }
        }
    }

    private fun clearDepthUnder(graphics: GuiGraphics, box: UiRect) {
        val extent = targetExtent(graphics.pose().last().pose(), box.x, box.y, box.width, box.height)
        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val parentLayer = layerStack.lastOrNull()
        val mainTarget = Minecraft.getInstance().mainRenderTarget
        val targetWidth = parentLayer?.width ?: mainTarget.width
        val targetHeight = parentLayer?.height ?: mainTarget.height
        val left = floor(extent[0] * guiScale).toInt().coerceIn(0, targetWidth)
        val top = floor(extent[1] * guiScale).toInt().coerceIn(0, targetHeight)
        val right = ceil(extent[2] * guiScale).toInt().coerceIn(0, targetWidth)
        val bottom = ceil(extent[3] * guiScale).toInt().coerceIn(0, targetHeight)
        if (right <= left || bottom <= top) {
            return
        }
        val scissorWasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        val previousBox = IntArray(4)
        if (scissorWasEnabled) {
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, previousBox)
        }
        GlStateManager._enableScissorTest()
        GlStateManager._scissorBox(left, targetHeight - bottom, right - left, bottom - top)
        GlStateManager._depthMask(true)
        GlStateManager._clearDepth(1.0)
        GlStateManager._clear(GL11.GL_DEPTH_BUFFER_BIT, false)
        if (scissorWasEnabled) {
            GlStateManager._scissorBox(previousBox[0], previousBox[1], previousBox[2], previousBox[3])
        } else {
            GlStateManager._disableScissorTest()
        }
    }

    private fun clippedOut(graphics: GuiGraphics, box: UiRect): Boolean {
        val clip = scissorStack.lastOrNull() ?: return false
        val extent = targetExtent(graphics.pose().last().pose(), box.x, box.y, box.width, box.height)
        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        val left = floor(extent[0] * guiScale).toInt()
        val top = floor(extent[1] * guiScale).toInt()
        val right = ceil(extent[2] * guiScale).toInt()
        val bottom = ceil(extent[3] * guiScale).toInt()
        return right <= clip[0] || left >= clip[2] || bottom <= clip[1] || top >= clip[3]
    }

    private fun pushScissor(graphics: GuiGraphics, rect: UiRect) {
        flushRects(graphics)
        val extent = targetExtent(graphics.pose().last().pose(), rect.x, rect.y, rect.width, rect.height)
        val guiScale = com.dimalab.storymodengine.client.ui.UiScale.pixelsPerUnit()
        var left = floor(extent[0] * guiScale).toInt()
        var top = floor(extent[1] * guiScale).toInt()
        var right = ceil(extent[2] * guiScale).toInt()
        var bottom = ceil(extent[3] * guiScale).toInt()
        scissorStack.lastOrNull()?.let { outer ->
            left = maxOf(left, outer[0])
            top = maxOf(top, outer[1])
            right = minOf(right, outer[2])
            bottom = minOf(bottom, outer[3])
        }
        val box = intArrayOf(left, top, maxOf(left, right), maxOf(top, bottom))
        scissorStack.addLast(box)
        applyScissor(box)
    }

    private fun popScissor(graphics: GuiGraphics) {
        flushRects(graphics)
        scissorStack.removeLastOrNull()
        val outer = scissorStack.lastOrNull()
        if (outer == null) {
            GlStateManager._disableScissorTest()
        } else {
            applyScissor(outer)
        }
    }

    private fun applyScissor(box: IntArray) {
        val parentLayer = layerStack.lastOrNull()
        val targetHeight = parentLayer?.height ?: Minecraft.getInstance().mainRenderTarget.height
        GlStateManager._enableScissorTest()
        GlStateManager._scissorBox(box[0], targetHeight - box[3], box[2] - box[0], box[3] - box[1])
    }

    private fun suspendScissor(): List<IntArray> {
        if (scissorStack.isEmpty()) return emptyList()
        val saved = scissorStack.toList()
        scissorStack.clear()
        GlStateManager._disableScissorTest()
        return saved
    }

    private fun resumeScissor(saved: List<IntArray>) {
        if (saved.isEmpty()) return
        scissorStack.addAll(saved)
        applyScissor(saved.last())
    }

    private fun targetExtent(pose: Matrix4f, x: Float, y: Float, width: Float, height: Float): FloatArray {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (corner in 0 until 4) {
            val pointX = if (corner == 0 || corner == 3) x else x + width
            val pointY = if (corner < 2) y else y + height
            val targetX = pose.m00() * pointX + pose.m10() * pointY + pose.m30()
            val targetY = pose.m01() * pointX + pose.m11() * pointY + pose.m31()
            minX = minOf(minX, targetX)
            maxX = maxOf(maxX, targetX)
            minY = minOf(minY, targetY)
            maxY = maxOf(maxY, targetY)
        }
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    private fun drawScrollbars(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean) {
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        val thumbColor = if (node.scrollbarHovered) style.scrollbarThumbColor or (0xFF shl 24) else style.scrollbarThumbColor
        for (bar in UiScrolling.scrollbars(node)) {
            val radius = min(bar.trackWidth, bar.trackHeight) / 2f
            fillRect(
                graphics, bar.trackX, bar.trackY, bar.trackWidth, bar.trackHeight,
                applyOpacity(style.scrollbarTrackColor, opacity), cornerRadius = radius,
            )
            fillRect(
                graphics, bar.thumbX, bar.thumbY, bar.thumbWidth, bar.thumbHeight,
                applyOpacity(thumbColor, opacity), cornerRadius = radius,
            )
        }
    }

    private fun drawTextEdit(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean) {
        val edit = node.textEdit ?: return
        val rect = node.layoutRect
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        val lineHeight = edit.lineHeight
        val originX = rect.x - edit.scrollX
        val originY = rect.y - edit.scrollY
        val lines = edit.lines
        val shown = edit.shown()

        if (edit.focused && edit.hasSelection) {
            val start = edit.selectionStart
            val end = edit.selectionEnd
            for ((index, line) in lines.withIndex()) {
                if (line.end < start || line.start > end) {
                    continue
                }
                val lineY = originY + index * lineHeight
                if (lineY + lineHeight < rect.y || lineY > rect.y + rect.height) {
                    continue
                }
                val from = max(line.start, start)
                val to = min(line.end, end)
                val x0 = originX + edit.widthBetween(line.start, from)
                val trailing = if (end > line.end && index < lines.lastIndex) 2f else 0f
                val x1 = originX + edit.widthBetween(line.start, to) + trailing
                if (x1 > x0) {
                    fillRect(graphics, x0, lineY, x1 - x0, lineHeight, applyOpacity(edit.selectionColor, opacity))
                }
            }
        }

        val showPlaceholder = edit.text.isEmpty() && edit.placeholder.isNotEmpty()
        val baseColor = if (showPlaceholder) edit.placeholderColor else (style.foregroundColor ?: 0xFFFFFF) or (0xFF shl 24)
        val color = applyOpacity(baseColor, opacity)
        if (color ushr 24 >= 4) {
            if (showPlaceholder) {
                edit.face.draw(graphics.pose().last().pose(), edit.placeholder, 0, edit.placeholder.length, rect.x, rect.y, edit.scale, color, null)
            } else {
                for ((index, line) in lines.withIndex()) {
                    val lineY = originY + index * lineHeight
                    if (line.end <= line.start || lineY + lineHeight < rect.y || lineY > rect.y + rect.height) {
                        continue
                    }
                    edit.face.draw(graphics.pose().last().pose(), shown, line.start, line.end, originX, lineY, edit.scale, color, style.textEffects)
                }
            }
        }

        if (edit.focused && edit.enabled && !edit.readOnly && edit.caretLit(System.nanoTime())) {
            val line = edit.lineOf(edit.caret)
            val caretX = originX + edit.widthBetween(lines[line].start, edit.caret)
            val caretY = originY + line * lineHeight
            fillRect(graphics, caretX, caretY, 1f, lineHeight, applyOpacity(edit.caretColor, opacity))
        }
    }

    private fun applyOpacity(color: Int, opacity: Float): Int {
        if (opacity >= 1f) {
            return color
        }
        val alpha = ((color ushr 24) and 0xFF).let { if (it == 0) 0xFF else it }
        val scaledAlpha = (alpha * opacity.coerceIn(0f, 1f)).toInt().coerceIn(0, 0xFF)
        return (color and 0x00FFFFFF) or (scaledAlpha shl 24)
    }

}

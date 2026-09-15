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
import com.dimalab.storymodengine.client.ui.input.SmeUiInputController
import com.dimalab.storymodengine.client.ui.layout.UiScrolling
import com.dimalab.storymodengine.client.ui.layout.UiTransforms
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LightTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.lwjgl.opengl.GL11
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin

/**
 * Every box in the tree — backgrounds, borders, and the widget chrome — is drawn through the
 * framework's own batched SDF pipeline ([UiRectBatch]/[UiRectShader]), which is what gives the UI
 * rounded corners, gradients, sub-pixel positioning and anti-aliased edges that `GuiGraphics` cannot
 * express at all. `GuiGraphics` is still the path for the things vanilla already owns well — text,
 * items, entities, textures — so the two pipelines interleave, and painter's order between them is
 * maintained explicitly by [flushRects] (see its doc).
 *
 * If the shader fails to compile the renderer degrades to the old pure-`GuiGraphics` behaviour
 * (square corners, no gradients) rather than drawing nothing.
 *
 * `clip`/scroll still use [GuiGraphics.enableScissor], a straight-rectangle scissor rather than a
 * rounded one; nested scissor regions across ancestor/descendant boundaries aren't composed
 * (vanilla's own scissor API replaces rather than intersects). Rounded and nested clipping need
 * render-to-texture layers, a later pass.
 */
object SmeUiRenderer {

    private const val TRANSPARENT = 0

    /** Vanilla's slot size: items are modelled and decorated for a 16×16 square. */
    private const val VANILLA_SLOT = 16f

    /** How much of its box an entity fills, leaving a little air around the model. */
    private const val ENTITY_FIT = 0.92f

    /** The z vanilla draws an inventory entity at. */
    private const val ENTITY_DEPTH = 50.0

    /** Layers currently being rendered into, innermost last — see [renderThroughLayer]. */
    private val layerStack = ArrayDeque<UiFramebuffer>()

    /** The pointer in screen coordinates this frame — what a mouse-following entity turns toward. */
    private var screenMouseX = 0f
    private var screenMouseY = 0f

    /** Draws one screen's or HUD overlay's tree; [hoveredNode] is what its own input controller has under the pointer. */
    fun render(graphics: GuiGraphics, root: UiNode, popups: List<UiNode>, mouseX: Float, mouseY: Float, hoveredNode: UiNode? = null) {
        screenMouseX = mouseX
        screenMouseY = mouseY
        drawNode(graphics, root, mouseX, mouseY)
        for (popup in popups) {
            drawPopup(graphics, popup, mouseX, mouseY)
        }
        flushRects(graphics)
        drawItemTooltip(graphics, hoveredNode, mouseX, mouseY)
    }

    /** The vanilla tooltip of the item under the cursor, over everything else the screen drew. */
    private fun drawItemTooltip(graphics: GuiGraphics, hoveredNode: UiNode?, mouseX: Float, mouseY: Float) {
        val node = hoveredNode ?: return
        if (node.type != UiNodeType.ITEM || !node.itemTooltip || node.itemStack.isEmpty) {
            return
        }
        graphics.renderTooltip(Minecraft.getInstance().font, node.itemStack, mouseX.toInt(), mouseY.toInt())
        graphics.flush()
    }

    /**
     * Draws everything batched so far, in the right order relative to `GuiGraphics`.
     *
     * The two pipelines buffer independently, so "draw A through GuiGraphics, then B through the
     * batch" only reaches the screen in that order if A's buffer is emptied first — hence the
     * `graphics.flush()` before the batch's own draw. Call this before any `GuiGraphics` draw and
     * around any scissor change (vanilla flushes only its own buffer when the scissor moves, which
     * would otherwise clip batched rects that were appended before the change).
     */
    private fun flushRects(graphics: GuiGraphics) {
        graphics.flush()
        // The two batches never hold overlapping geometry at the same time (UiBatchBounds enforces
        // that as content is appended), so the order they are emptied in here cannot matter.
        UiRectBatch.draw()
        UiTexturedBatch.draw()
    }

    /** Popups are laid out by `UiLayoutPipeline` after the main tree; here each is drawn as a box of its own, on top. */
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
            // The very matrix input inverts to hit-test this node, so what is drawn is exactly what is clickable.
            poseStack.last().pose().mul(UiTransforms.localPose(style, rect))
        }

        if (style.backdropBlurRadius > 0f && UiBlur.isAvailable() && UiLayerCompositor.isAvailable()) {
            drawBackdrop(graphics, node, style)
        }
        if (needsLayer(node, style)) {
            renderThroughLayer(graphics, node, style, mouseX, mouseY)
        } else {
            renderDirect(graphics, node, style, mouseX, mouseY, clipWithScissor = true, fadeWithOpacity = true)
        }
        if (hasTransform) {
            poseStack.popPose()
        }
    }

    /**
     * A layer is needed whenever a node's painting cannot be expressed by drawing its children
     * straight onto the screen underneath it:
     *
     * - **Fading a subtree.** Applying opacity per node lets overlapping children show through each
     *   other; compositing the finished subtree once fades it as a single image, which is what a
     *   half-transparent panel is expected to look like.
     * - **Clipping.** Vanilla's scissor is a plain rectangle and *replaces* the active region rather
     *   than intersecting it, so it can neither follow a corner radius nor survive nesting — a
     *   scrollable panel inside another one would escape its parent. A layer clips by masking its own
     *   composite, which rounds and nests for free.
     *
     * The layer is sized to the node's own rect, so a child drawn outside its parent's bounds is
     * clipped by an opacity layer that would not otherwise have clipped it.
     */
    private fun needsLayer(node: UiNode, style: UiComputedStyle): Boolean {
        if (!UiLayerCompositor.isAvailable()) {
            return false
        }
        if (style.opacity < 1f && node.children.isNotEmpty()) {
            return true
        }
        // Vanilla draws items and entities fully opaque, so fading one means compositing it as an image.
        if (style.opacity < 1f && (node.type == UiNodeType.ITEM || node.type == UiNodeType.ENTITY)) {
            return true
        }
        // A blur can only filter the finished subtree, and a layer is the one place that exists as a texture.
        if (style.blurRadius > 0f && UiBlur.isAvailable()) {
            return true
        }
        return style.clip || style.scrollableVertical || style.scrollableHorizontal
    }

    /** Whether drawing [node] cuts its children off at its own rect — input must not reach a child where it is not drawn. */
    fun clipsChildren(node: UiNode): Boolean {
        val style = node.style
        if (UiLayerCompositor.isAvailable()) {
            return needsLayer(node, style)
        }
        return style.clip || style.scrollableVertical || style.scrollableHorizontal
    }

    /**
     * Frosted glass: copies what has already been drawn behind [node] out of the current render target,
     * blurs it, and puts it back under the node before the node draws itself.
     *
     * The capture is padded by three sigmas so the blur along the node's edge is fed by the real
     * neighbouring pixels rather than the capture's own clamped border, and it is taken from the node's
     * *transformed* bounds so a rotated or scaled node still blurs what is actually behind it. Inside a
     * layer the backdrop is that layer's own content, not the world — the same "backdrop root" rule CSS
     * applies to an element nested in an opacity or filter group.
     */
    private fun drawBackdrop(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle) {
        val rect = node.layoutRect
        flushRects(graphics)

        val guiScale = Minecraft.getInstance().window.guiScale.toFloat()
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
        // Whatever is already pending belongs under the layer, and must reach the screen before the
        // draw target moves off-screen.
        flushRects(graphics)

        val guiScale = Minecraft.getInstance().window.guiScale.toFloat()
        // A blurred subtree needs transparent room around it. Sized to the node alone, the blur's edge
        // clamp keeps re-sampling the outermost, anti-aliased and so partly transparent texel, and the
        // result darkens inward instead of fading outward the way CSS blur() does. Three sigmas is where
        // the gaussian has effectively reached zero.
        val bleed = if (style.blurRadius > 0f && UiBlur.isAvailable()) ceil(style.blurRadius * 3f) else 0f
        val layerX = rect.x - bleed
        val layerY = rect.y - bleed
        val layerWidth = rect.width + bleed * 2f
        val layerHeight = rect.height + bleed * 2f
        val pixelWidth = ceil(layerWidth * guiScale).toInt().coerceAtLeast(1)
        val pixelHeight = ceil(layerHeight * guiScale).toInt().coerceAtLeast(1)
        val layer = UiFramebufferPool.acquire(pixelWidth, pixelHeight)

        val poseStack = graphics.pose()
        // RenderSystem.backupProjectionMatrix() keeps a single slot rather than a stack, so a nested
        // layer would overwrite its parent's saved matrix and the parent would "restore" to the
        // child's projection. Saving locally is what makes layers nest at all — and nesting is the
        // whole reason clipping moved off the scissor.
        val previousProjection = Matrix4f(RenderSystem.getProjectionMatrix())
        val previousSorting = RenderSystem.getVertexSorting()
        val parentLayer = layerStack.lastOrNull()

        layerStack.addLast(layer)
        layer.bindAndClear()
        // Only the X/Y extents differ from vanilla's own GUI projection — the near/far pair stays 1000
        // and 21000 to match the model-view's -11000 z translate, so content written for the screen
        // renders into a layer unchanged.
        RenderSystem.setProjectionMatrix(
            Matrix4f().setOrtho(0f, layerWidth, layerHeight, 0f, 1000f, 21000f),
            VertexSorting.ORTHOGRAPHIC_Z,
        )
        // Inside its layer the node is drawn untransformed, from the layer's own corner. Everything the pose held until
        // now — this node's transform, its ancestors', the enclosing layer's offset — is applied exactly once, when the
        // finished layer is composited below with that same pose. Appending to it here instead would transform the
        // content on the way into the layer and again on the way out.
        poseStack.pushPose()
        poseStack.last().pose().identity().translate(-layerX, -layerY, 0f)
        poseStack.last().normal().identity()

        renderDirect(graphics, node, style, mouseX, mouseY, clipWithScissor = false, fadeWithOpacity = false)

        flushRects(graphics)
        poseStack.popPose()
        layerStack.removeLast()

        // Filtered while the finished subtree is still a premultiplied texture of its own, which is what
        // keeps its transparent areas from bleeding dark into the edges of whatever it contains.
        val blurred = if (style.blurRadius > 0f && UiBlur.isAvailable()) {
            UiBlur.blur(layer.framebufferId, 0, 0, layer.width, layer.height, style.blurRadius * guiScale)
        } else {
            null
        }

        RenderSystem.setProjectionMatrix(previousProjection, previousSorting)
        // A layer inside another layer composites into its parent, not onto the screen.
        if (parentLayer != null) {
            parentLayer.bind()
        } else {
            Minecraft.getInstance().mainRenderTarget.bindWrite(true)
        }

        UiLayerCompositor.draw(
            // Growing the corner radius by the bleed gives exactly the node's rounded rect offset outward,
            // so the mask keeps the whole soft edge; with no blur the bleed is zero and nothing changes.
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
        drawContent(graphics, node, rect.x.toInt(), rect.y.toInt(), (rect.x + rect.width).toInt(), (rect.y + rect.height).toInt(), mouseX, mouseY, style, fadeWithOpacity)

        // Only reached when layers are unavailable: the scissor is in window coordinates, which no
        // longer mean anything once rendering has been redirected into a layer's own viewport.
        val needsScissor = clipWithScissor && (style.clip || style.scrollableVertical || style.scrollableHorizontal)
        if (needsScissor) {
            flushRects(graphics)
            graphics.enableScissor(rect.x.toInt(), rect.y.toInt(), (rect.x + rect.width).toInt(), (rect.y + rect.height).toInt())
        }
        val scrollX = if (style.scrollableHorizontal) -node.scrollOffsetX else 0f
        val scrollY = if (style.scrollableVertical) -node.scrollOffsetY else 0f
        if (scrollX != 0f || scrollY != 0f) {
            poseStack.pushPose()
            poseStack.translate(scrollX.toDouble(), scrollY.toDouble(), 0.0)
        }
        for (child in node.children) {
            // Popups are drawn on top of everything by render(), not where they were composed.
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
            flushRects(graphics)
            graphics.disableScissor()
        }
    }

    /** Background, gradient, border and corner rounding all resolve to a single batched quad. */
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
        // Inside a layer the whole subtree is faded once at composite time, so fading here as well
        // would apply the node's opacity twice.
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

    /**
     * Appends one box to the batch, or falls back to `GuiGraphics`' square-cornered equivalent when
     * the shader is unavailable — see [UiRectShader]'s link check for when that happens.
     */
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
            UiNodeType.TEXT -> drawText(graphics, node, style, font, fadeWithOpacity)
            UiNodeType.IMAGE -> drawImage(graphics, node, style, fadeWithOpacity)
            UiNodeType.ITEM -> drawItem(graphics, node, style)
            UiNodeType.ENTITY -> drawEntity(graphics, node, style)
            UiNodeType.TEXT_EDIT -> drawTextEdit(graphics, node, style, font, fadeWithOpacity)
            UiNodeType.LAYOUT, UiNodeType.POPUP -> Unit
        }
    }

    /**
     * Text goes through vanilla's own `Font` for shaping and atlas paging, but its glyphs are captured
     * into this framework's batch ([UiTextCapture]) rather than drawn by vanilla — so text obeys the
     * same ordering and batching rules as everything else the UI draws, and `fontSize` becomes a real
     * scale instead of the silently-ignored style property it used to be.
     */
    private fun drawText(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, font: Font, fadeWithOpacity: Boolean) {
        val lines = node.textLines
        if (lines.isEmpty()) {
            return
        }
        val color = applyOpacity((style.foregroundColor ?: 0xFFFFFF) or (0xFF shl 24), if (fadeWithOpacity) style.opacity else 1f)
        // Vanilla's Font reads a colour with almost no alpha as "no alpha given" and draws it fully opaque,
        // so a label faded that far has to be skipped, or fading it out would snap it back to full strength.
        if (color ushr 24 < 4) {
            return
        }
        val scale = textScale(style, font)

        // layoutRect is the node's outer box — padding included (see UiLayoutPipeline's placement), so
        // text has to be inset explicitly or a padded label draws into its own corner instead of the
        // middle of the box its background painted.
        val rect = node.layoutRect
        val contentLeft = rect.x + style.paddingLeft
        val contentTop = rect.y + style.paddingTop
        val contentWidth = (rect.width - style.paddingLeft - style.paddingRight).coerceAtLeast(0f)
        val lineHeight = font.lineHeight * scale

        val revealed = node.textRevealed
        for ((index, line) in lines.withIndex()) {
            // Alignment is per line, the way a paragraph is aligned, not one offset for the whole block — and always by
            // the whole line, so a line still being revealed does not slide as it fills in.
            val lineWidth = font.width(line) * scale
            val lineX = when (style.textAlign) {
                UiAlign.CENTER -> contentLeft + (contentWidth - lineWidth) / 2f
                UiAlign.END -> contentLeft + contentWidth - lineWidth
                else -> contentLeft
            }
            val lineY = contentTop + index * lineHeight

            var drawn = line
            if (revealed != null) {
                val start = node.textLineRanges.getOrElse(index * 2) { 0 }
                val end = node.textLineRanges.getOrElse(index * 2 + 1) { 0 }
                if (revealed <= start) {
                    break
                }
                if (revealed < end) {
                    val textStyle = net.minecraft.network.chat.Style.EMPTY.withBold(style.fontBold).withItalic(style.fontItalic)
                    drawn = net.minecraft.util.FormattedCharSequence.forward(node.textValue.substring(start, revealed), textStyle)
                }
            }

            if (!UiTexturedBatch.isAvailable()) {
                graphics.drawString(font, drawn, lineX.toInt(), lineY.toInt(), color, false)
                continue
            }
            // Scaling through the matrix handed to the glyph renderer (rather than scaling the quads
            // afterwards) keeps glyph advances and kerning correct at any size.
            val matrix = Matrix4f(graphics.pose().last().pose())
            matrix.translate(lineX, lineY, 0f)
            matrix.scale(scale, scale, 1f)
            font.drawInBatch(
                drawn, 0f, 0f, color, false, matrix, UiTextCapture,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT,
            )
        }
    }

    /** `fontSize` is read as the line height the caller wants, so the default size is a scale of exactly 1. */
    private fun textScale(style: UiComputedStyle, font: Font): Float {
        val requested = style.fontSize ?: return 1f
        return (requested / font.lineHeight.toFloat()).coerceAtLeast(0.01f)
    }

    /**
     * The texture is stretched over the node's content box according to `imageFit`, tinted and faded
     * through the vertex colour, and cut by the node's rounded outer box — the same box its background
     * paints, so an image and its background always share their corners.
     */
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
                // The quad stays the whole box; the crop happens in texture space instead.
                val scale = max(boxWidth / textureWidth, boxHeight / textureHeight)
                val visibleU = boxWidth / (textureWidth * scale)
                val visibleV = boxHeight / (textureHeight * scale)
                u0 = (1f - visibleU) / 2f
                u1 = u0 + visibleU
                v0 = (1f - visibleV) / 2f
                v1 = v0 + visibleV
            }
        }

        // A tint given as plain RGB has no alpha byte; treat that as opaque rather than invisible.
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

    /** The node's box inside its padding, or null when nothing is left of it. */
    private fun contentBox(node: UiNode, style: UiComputedStyle): UiRect? {
        val rect = node.layoutRect
        val width = rect.width - style.paddingLeft - style.paddingRight
        val height = rect.height - style.paddingTop - style.paddingBottom
        if (width <= 0f || height <= 0f) {
            return null
        }
        return UiRect(rect.x + style.paddingLeft, rect.y + style.paddingTop, width, height)
    }

    /**
     * Drawn by vanilla at 16×16 and scaled onto the content box, badges included, so an item shows exactly what it does in
     * a vanilla slot — mod decorations too — at whatever size layout gave it. Depth scales with the smaller axis, so a
     * stretched block model keeps a sensible thickness.
     */
    private fun drawItem(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle) {
        val stack = node.itemStack
        if (stack.isEmpty) {
            return
        }
        val box = contentBox(node, style) ?: return
        flushRects(graphics)
        clearDepthUnder(graphics, box)
        val pose = graphics.pose()
        pose.pushPose()
        pose.translate(box.x.toDouble(), box.y.toDouble(), 0.0)
        val scaleX = box.width / VANILLA_SLOT
        val scaleY = box.height / VANILLA_SLOT
        pose.scale(scaleX, scaleY, min(scaleX, scaleY))
        graphics.renderItem(stack, 0, 0)
        graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0)
        graphics.flush()
        pose.popPose()
    }

    /**
     * An entity scaled to fit its content box and standing on its bottom edge. Rendered the way vanilla draws the player in
     * the inventory (`InventoryScreen.renderEntityInInventory`), but for any entity, and turned by the node's
     * [UiEntityRotation].
     */
    private fun drawEntity(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle) {
        val entity = resolveEntity(node) ?: return
        val box = contentBox(node, style) ?: return
        if (entity.bbWidth <= 0f || entity.bbHeight <= 0f) {
            return
        }
        val scale = min(box.width / entity.bbWidth, box.height / entity.bbHeight) * ENTITY_FIT
        val footX = box.x + box.width / 2f
        val footY = box.y + box.height

        // Body yaw, head yaw, head pitch, and the pitch the model is viewed from.
        val (bodyYaw, headYaw, headPitch, viewPitch) = when (val rotation = node.entityRotation) {
            UiEntityRotation.FollowMouse -> {
                // Toward the cursor from the entity's eyes, measured in the node's own space so a moved, scaled or
                // scrolled entity still looks where the pointer really is. Same softening and ratios as vanilla.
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
        // The real frame's partial tick keeps a portrait's animation as smooth as the world's (a fixed 1 would step it once
        // per tick). A preview NPC is never ticked, so it brings a clock of its own.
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
                    // A model's static parts are queued for one instanced draw. The world drained that queue long before the UI
                    // draws, so what is in it now belongs to this entity alone — drawn here, under this portrait's matrices.
                    InstanceFlush.flushPending()
                }
            }
        }
        dispatcher.setRenderShadow(true)
        pose.popPose()
        Lighting.setupFor3DItems()
    }

    /**
     * The entity an ENTITY node shows: given directly, by network id, or — for `Npc(name)` — the loaded NPC with that script
     * name, falling back to a stand-in built from the template of that name.
     */
    private fun resolveEntity(node: UiNode): Entity? {
        node.entity?.let { return it }
        node.entityNetworkId?.let { id -> return ClientLevelLookup.get()?.getEntity(id) }
        val name = node.npcName ?: return null
        return ClientNpcLookup.find(name) ?: ClientNpcPreviews.get(name)
    }

    /** Hides a visible custom name tag for one draw. NPCs are covered by their renderer too, which draws no tag inside a portrait. */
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

    /** Turns [entity] for one draw and puts every angle back afterwards — current and previous tick — so the world never sees it. */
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

    /**
     * Clears depth under [box] in the current target. Items and entities are depth-tested 3D models; without this, one drawn
     * later could be hidden behind an earlier one's depth instead of painting over it like everything else in the UI.
     */
    private fun clearDepthUnder(graphics: GuiGraphics, box: UiRect) {
        val extent = targetExtent(graphics.pose().last().pose(), box.x, box.y, box.width, box.height)
        val guiScale = Minecraft.getInstance().window.guiScale.toFloat()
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
        // Without layers, clipping runs on vanilla's scissor, so the clear has to put back whatever box was active.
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

    /** `[minX, minY, maxX, maxY]` of a rect after [pose] — the current target's GUI units, since the pose maps into that target. */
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

    /** Drawn over the content in the container's own unscrolled space; geometry comes from [UiScrolling.scrollbars]. */
    private fun drawScrollbars(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, fadeWithOpacity: Boolean) {
        val opacity = if (fadeWithOpacity) style.opacity else 1f
        // Under the pointer or while dragged, the thumb shows its colour at full strength.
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

    /**
     * The inside of a TextField ([com.dimalab.storymodengine.client.ui.UiTextEditState]): the selection, the text or its
     * placeholder, and the blinking caret, all offset by the field's scroll. The node clips to its own rect, so text
     * scrolled past an edge is cut there.
     */
    private fun drawTextEdit(graphics: GuiGraphics, node: UiNode, style: UiComputedStyle, font: Font, fadeWithOpacity: Boolean) {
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
                val x0 = originX + edit.widthBetween(font, line.start, from)
                // A selection that runs on past this line's end covers the line break too.
                val trailing = if (end > line.end && index < lines.lastIndex) 2f else 0f
                val x1 = originX + edit.widthBetween(font, line.start, to) + trailing
                if (x1 > x0) {
                    fillRect(graphics, x0, lineY, x1 - x0, lineHeight, applyOpacity(edit.selectionColor, opacity))
                }
            }
        }

        val showPlaceholder = edit.text.isEmpty() && edit.placeholder.isNotEmpty()
        val baseColor = if (showPlaceholder) edit.placeholderColor else (style.foregroundColor ?: 0xFFFFFF) or (0xFF shl 24)
        val color = applyOpacity(baseColor, opacity)
        // As in drawText: vanilla's Font would draw an almost transparent colour fully opaque.
        if (color ushr 24 >= 4) {
            if (showPlaceholder) {
                drawTextRun(graphics, font, edit.placeholder, rect.x, rect.y, edit.scale, color)
            } else {
                for ((index, line) in lines.withIndex()) {
                    val lineY = originY + index * lineHeight
                    if (line.end <= line.start || lineY + lineHeight < rect.y || lineY > rect.y + rect.height) {
                        continue
                    }
                    drawTextRun(graphics, font, shown.substring(line.start, line.end), originX, lineY, edit.scale, color)
                }
            }
        }

        if (edit.focused && edit.enabled && !edit.readOnly && edit.caretLit(System.nanoTime())) {
            val line = edit.lineOf(edit.caret)
            val caretX = originX + edit.widthBetween(font, lines[line].start, edit.caret)
            val caretY = originY + line * lineHeight
            fillRect(graphics, caretX, caretY, 1f, lineHeight, applyOpacity(edit.caretColor, opacity))
        }
    }

    /** One run of text through the framework's glyph batch, scaled the way drawText scales it. */
    private fun drawTextRun(graphics: GuiGraphics, font: Font, text: String, x: Float, y: Float, scale: Float, color: Int) {
        if (!UiTexturedBatch.isAvailable()) {
            graphics.drawString(font, text, x.toInt(), y.toInt(), color, false)
            return
        }
        val matrix = Matrix4f(graphics.pose().last().pose())
        matrix.translate(x, y, 0f)
        matrix.scale(scale, scale, 1f)
        font.drawInBatch(text, 0f, 0f, color, false, matrix, UiTextCapture, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT)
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

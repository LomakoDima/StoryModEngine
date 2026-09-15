package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.dimalab.storymodengine.client.ui.LocalUiData
import com.dimalab.storymodengine.client.ui.UiBoxMode
import com.dimalab.storymodengine.client.ui.UiComposition
import com.dimalab.storymodengine.client.ui.UiData
import com.dimalab.storymodengine.client.ui.UiEvent
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.UiScope
import com.dimalab.storymodengine.client.ui.input.SmeUiInputController
import com.dimalab.storymodengine.client.ui.layout.UiLayoutPipeline
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicies
import com.dimalab.storymodengine.client.ui.render.SmeUiRenderer
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag

/** The surface a HUD composable is running in — what [HudPointerCapture] asks the host about. */
internal val LocalHudSurface = staticCompositionLocalOf<UiHudSurface?> { null }

/**
 * One shown HUD overlay: its own composition, data, input controller and popups — the HUD counterpart of
 * `SmeUiScreen`, running the same frame (hover, recompose, layout, draw) from a HUD layer instead of a screen. Nothing
 * here depends on `Minecraft.screen`, which is what lets an overlay live on while screens open and close over it.
 */
class UiHudSurface internal constructor(
    val definition: UiHudDefinition,
    val sessionId: Int?,
    initialState: CompoundTag,
    internal val sequence: Long,
) {

    private val data = UiData(initialState)
    private val root = UiNode(UiNodeType.LAYOUT).also { it.measurePolicy = UiMeasurePolicies.box(UiBoxMode.STACK) }
    private val composition = UiComposition(root)
    private val input = SmeUiInputController()
    private var popups: List<UiNode> = emptyList()

    init {
        val scope = UiScope(sessionId)
        composition.setContent {
            CompositionLocalProvider(LocalUiData provides data, LocalHudSurface provides this) {
                definition.content(scope)
            }
        }
    }

    fun applyPatch(patch: CompoundTag, removed: List<String>) {
        data.applyPatch(patch, removed)
    }

    /** One frame at the given screen size; the pointer is off-screen (negative) unless this surface holds it. */
    internal fun render(graphics: GuiGraphics, width: Float, height: Float, pointerX: Float, pointerY: Float, nowNanos: Long) {
        input.updateHover(root, popups, pointerX, pointerY)
        composition.sendFrame(nowNanos)
        popups = UiLayoutPipeline.layout(root, width, height, nowNanos)
        input.afterLayout(popups, UiLayoutPipeline.currentFrame)
        SmeUiRenderer.render(graphics, root, popups, pointerX, pointerY, input.hoveredNode)
    }

    internal fun mouseClicked(x: Float, y: Float, button: Int) = input.mouseClicked(root, popups, x, y, button)

    internal fun mouseReleased(x: Float, y: Float, button: Int) = input.mouseReleased(root, popups, x, y, button)

    internal fun mouseDragged(x: Float, y: Float, button: Int) = input.mouseDragged(root, popups, x, y, button)

    internal fun mouseScrolled(x: Float, y: Float, delta: Float) = input.mouseScrolled(root, popups, x, y, delta)

    /**
     * A key for this overlay: to its focused node first, as on a screen. A HUD usually has nothing focused, so the key is
     * then offered to every node declaring `onKeyInput`, in tree order, until one takes it.
     */
    internal fun keyPressed(key: Int, modifiers: Int): Boolean {
        if (input.keyPressed(root, popups, key, modifiers)) {
            return true
        }
        return offerKey(root, UiEvent(0f, 0f, key = key, modifiers = modifiers))
    }

    private fun offerKey(node: UiNode, event: UiEvent): Boolean {
        if (node.style.disabled) {
            return false
        }
        if (node.handlers.onKeyInput.any { it(event) }) {
            return true
        }
        return node.children.any { it.type != UiNodeType.POPUP && offerKey(it, event) }
    }

    internal fun dispose() {
        composition.dispose()
        input.reset()
    }
}

package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.api.entity.NpcAnimationMode
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicy
import com.dimalab.storymodengine.client.ui.motion.UiMotionState
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import org.joml.Matrix3x2f
import kotlin.math.abs

enum class UiNodeType { LAYOUT, TEXT, IMAGE, ITEM, ENTITY, POPUP, TEXT_EDIT }

/**
 * The render-tree node [SmeUiApplier] mutates on Compose's behalf. One `UiNode` per emitted
 * composable — `Box`/`Column`/`Row`/`Text`/etc. in [UiCompose] each build one of these via
 * `ComposeNode<UiNode, SmeUiApplier>`, storing their own per-type payload directly on it (no
 * separate "widget state" hierarchy — this node *is* the state, updated in place every
 * recomposition, exactly like a real Compose UI node).
 */
class UiNode(val type: UiNodeType) {

    var debugId: String? = null
    val children: MutableList<UiNode> = mutableListOf()
    var modifier: Modifier = Modifier

    /** The node this one was inserted under by [SmeUiApplier]; null for a root or a node taken out of the tree. Keys bubble along it. */
    var parent: UiNode? = null
        internal set

    // Resolved once per layout pass from [modifier] — see layout/UiLayoutPipeline.
    var style: UiComputedStyle = UiComputedStyle()
    var handlers: UiEventHandlers = UiEventHandlers()

    // Transitions/animation carried between frames; created on the node's first layout.
    internal var motion: UiMotionState? = null

    /**
     * Whether the cursor is over this node or any of its descendants, and whether a press that started there is
     * still held — set by input/SmeUiInputController, read when resolving `Modifier.hovered`/`pressed` styles.
     */
    var hovered: Boolean = false
        internal set
    var pressed: Boolean = false
        internal set

    /**
     * Whether this node holds keyboard focus, and whether that focus came from the keyboard — set by
     * input/SmeUiInputController, read when resolving `Modifier.focused`/`focusVisible` styles.
     */
    var focused: Boolean = false
        internal set
    var focusVisible: Boolean = false
        internal set

    /** The layout pass that last measured this node (`UiLayoutPipeline.currentFrame`); an older one means it is no longer on screen. */
    internal var layoutFrame: Long = -1L

    // LAYOUT-only.
    var measurePolicy: UiMeasurePolicy? = null

    // TEXT-only.
    var textValue: String = ""

    /**
     * The lines [textValue] was broken into by the most recent layout pass. Rendering draws exactly
     * these rather than re-wrapping, so what is drawn can never disagree with the size layout gave the node.
     */
    var textLines: List<FormattedCharSequence> = emptyList()

    /** Where each of [textLines] starts and ends in [textValue], two ints per line — so a partial reveal cuts these lines. */
    var textLineRanges: IntArray = IntArray(0)

    /** How many characters of [textValue] are drawn, for a typewriter reveal; null draws all. Layout always uses the full text. */
    var textRevealed: Int? = null

    // IMAGE-only.
    var imageSource: String = ""

    // ITEM-only.
    var itemStack: ItemStack = ItemStack.EMPTY

    /** Show the vanilla item tooltip while this item is under the cursor. */
    var itemTooltip: Boolean = true

    // ENTITY-only.
    var entity: Entity? = null
    var entityNetworkId: Int? = null
    var entityRotation: UiEntityRotation = UiEntityRotation.FollowMouse

    /** For `Npc(name)`: the NPC's script name, resolved every frame by render/SmeUiRenderer. Null when the entity is given directly. */
    var npcName: String? = null

    /** A clip to play in this portrait only, and how — see client/model/UiModelRenderContext. Null mirrors the NPC's own clip. */
    var entityClip: String? = null
    var entityClipMode: NpcAnimationMode = NpcAnimationMode.LOOP

    /** Current angles for [UiEntityRotation.Drag], in degrees — changed by dragging the entity (input/SmeUiInputController). */
    var entityYaw: Float = 0f
    var entityPitch: Float = 0f

    // POPUP-only.
    /** Explicit anchor in screen coordinates; null anchors to [popupDefaultAnchor]. */
    var popupAnchor: UiRect? = null

    /** On-screen bounds of the node this popup was composed inside — recorded each layout by layout/UiTransforms. */
    var popupDefaultAnchor: UiRect = UiRect(0f, 0f, 0f, 0f)
        internal set
    var popupAlignment: UiPopupAlignment = UiPopupAlignment.BELOW_START
    var popupDismissOnOutside: Boolean = true
    var popupModal: Boolean = false
    var popupOnDismiss: (() -> Unit)? = null

    // TEXT_EDIT-only: the editable inside of a TextField — its text, caret, selection and history (see UiTextEditState).
    var textEdit: UiTextEditState? = null

    // Set once per layout pass by layout/UiLayoutPipeline; read by input routing and rendering.
    var layoutRect: UiRect = UiRect(0f, 0f, 0f, 0f)

    /**
     * Maps this node's layout space onto the screen (ancestors' transforms and scroll offsets, then its own) —
     * recomputed each layout by layout/UiTransforms; the renderer draws with the same matrices and input inverts them.
     */
    val screenTransform: Matrix3x2f = Matrix3x2f()

    /** Axis-aligned screen box around the transformed [layoutRect]. */
    var screenBounds: UiRect = UiRect(0f, 0f, 0f, 0f)
        internal set

    private val inverseTransform = Matrix3x2f()
    private var inverseState = INVERSE_STALE

    internal fun markTransformChanged() {
        inverseState = INVERSE_STALE
    }

    /** Screen → layout space, or null when the transform collapses the node to nothing (a zero scale). */
    internal fun inverseScreenTransform(): Matrix3x2f? {
        if (inverseState == INVERSE_STALE) {
            inverseState = if (abs(screenTransform.determinant()) < 1e-6f) {
                INVERSE_SINGULAR
            } else {
                screenTransform.invert(inverseTransform)
                INVERSE_VALID
            }
        }
        return if (inverseState == INVERSE_VALID) inverseTransform else null
    }

    // Transform-based scrolling (no re-layout): children keep their measured positions, and
    // layout/UiTransforms shifts them back by this offset, which drawing and hit-testing both use.
    // Range and easing are advanced each layout by layout/UiScrolling; the wheel and scrollbar are
    // handled in input/SmeUiInputController.
    var scrollOffsetX: Float = 0f
    var scrollOffsetY: Float = 0f

    /** How far each axis can travel: the content's extent past the box, never negative. */
    var scrollRangeX: Float = 0f
        internal set
    var scrollRangeY: Float = 0f
        internal set

    internal var scrollTargetX: Float = 0f
    internal var scrollTargetY: Float = 0f
    internal var scrollStartX: Float = 0f
    internal var scrollStartY: Float = 0f
    internal var scrollStartedAt: Long = Long.MIN_VALUE

    /** The pointer is over this container's scrollbar, or dragging it — drawn brighter. */
    internal var scrollbarHovered: Boolean = false

    private companion object {
        const val INVERSE_STALE = 0
        const val INVERSE_VALID = 1
        const val INVERSE_SINGULAR = 2
    }
}

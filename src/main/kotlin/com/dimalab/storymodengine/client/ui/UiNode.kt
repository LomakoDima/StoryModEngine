package com.dimalab.storymodengine.client.ui

import com.dimalab.storymodengine.api.entity.NpcAnimationMode
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicy
import com.dimalab.storymodengine.client.ui.motion.UiMotionState
import net.minecraft.util.FormattedCharSequence
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import org.joml.Matrix3x2f
import kotlin.math.abs

enum class UiNodeType { LAYOUT, TEXT, RICH_TEXT, IMAGE, ITEM, ENTITY, POPUP, TEXT_EDIT, CANVAS }

class UiNode(val type: UiNodeType) {

    var debugId: String? = null
    val children: MutableList<UiNode> = mutableListOf()
    var modifier: Modifier = Modifier

    var parent: UiNode? = null
        internal set

    var style: UiComputedStyle = UiComputedStyle()
    var handlers: UiEventHandlers = UiEventHandlers()

    internal var motion: UiMotionState? = null

    var hovered: Boolean = false
        internal set
    var pressed: Boolean = false
        internal set

    var focused: Boolean = false
        internal set
    var focusVisible: Boolean = false
        internal set

    var dragOver: Boolean = false
        internal set

    internal var reportedScroll: UiScrollInfo? = null
    internal var appliedScrollSerial: Long = Long.MIN_VALUE

    internal var layoutFrame: Long = -1L
    internal var styleFrame: Long = -1L
    internal var measureFrame: Long = -1L
    internal val measureCache = ArrayList<Pair<com.dimalab.storymodengine.client.ui.layout.UiConstraints, com.dimalab.storymodengine.client.ui.layout.UiPlaceable>>(2)

    internal var autoFocusDone: Boolean = false

    var measurePolicy: UiMeasurePolicy? = null

    var textValue: String = ""

    var textLineRanges: IntArray = IntArray(0)

    internal var textFace: com.dimalab.storymodengine.client.ui.text.font.UiFontFace =
        com.dimalab.storymodengine.client.ui.text.font.UiFonts.face(null, bold = false, italic = false)

    var textRevealed: Int? = null

    internal var textNaturalWidth: Float = 0f
    internal var textMeasuredValue: String? = null
    internal var textMeasuredFace: Any? = null
    internal var textMeasuredWrap: Float = Float.NaN
    internal var textMeasuredWidest: Float = 0f
    internal var ellipsisKey: Long = Long.MIN_VALUE
    internal var ellipsisCut: Int = 0
    internal var marqueeStartNanos: Long = 0L

    var canvasDraw: (UiCanvas.() -> Unit)? = null
    internal var canvasLastNanos: Long = 0L

    var richDocument: com.dimalab.storymodengine.common.text.RichTextDocument = com.dimalab.storymodengine.common.text.RichTextDocument.EMPTY

    var richTypewriter: UiTypewriter? = null

    internal var richLayout: UiRichTextLayout? = null
    internal var richUnits: List<UiRichUnit> = emptyList()
    internal var richUnitsKey: Any? = null

    var imageSource: String = ""

    var itemStack: ItemStack = ItemStack.EMPTY

    var itemTooltip: Boolean = true

    var itemDecorations: Boolean = true

    var entity: Entity? = null
    var entityNetworkId: Int? = null
    var entityRotation: UiEntityRotation = UiEntityRotation.FollowMouse

    var npcName: String? = null

    var entityClip: String? = null
    var entityClipMode: NpcAnimationMode = NpcAnimationMode.LOOP

    var entityYaw: Float = 0f
    var entityPitch: Float = 0f

    var popupAnchor: UiRect? = null

    var popupDefaultAnchor: UiRect = UiRect(0f, 0f, 0f, 0f)
        internal set
    var popupAlignment: UiPopupAlignment = UiPopupAlignment.BELOW_START
    var popupDismissOnOutside: Boolean = true
    var popupModal: Boolean = false
    var popupOnDismiss: (() -> Unit)? = null

    var textEdit: UiTextEditState? = null

    var layoutRect: UiRect = UiRect(0f, 0f, 0f, 0f)

    val screenTransform: Matrix3x2f = Matrix3x2f()

    var screenBounds: UiRect = UiRect(0f, 0f, 0f, 0f)
        internal set

    private val inverseTransform = Matrix3x2f()
    private var inverseState = INVERSE_STALE

    internal fun markTransformChanged() {
        inverseState = INVERSE_STALE
    }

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

    var scrollOffsetX: Float = 0f
    var scrollOffsetY: Float = 0f

    var scrollRangeX: Float = 0f
        internal set
    var scrollRangeY: Float = 0f
        internal set

    internal var scrollTargetX: Float = 0f
    internal var scrollTargetY: Float = 0f
    internal var scrollStartX: Float = 0f
    internal var scrollStartY: Float = 0f
    internal var scrollStartedAt: Long = Long.MIN_VALUE

    internal var scrollbarHovered: Boolean = false

    private companion object {
        const val INVERSE_STALE = 0
        const val INVERSE_VALID = 1
        const val INVERSE_SINGULAR = 2
    }
}

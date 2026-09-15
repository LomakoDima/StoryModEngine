package com.dimalab.storymodengine.client.ui.input

import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiEvent
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.layout.UiScrolling
import com.dimalab.storymodengine.client.ui.layout.UiTransforms
import com.dimalab.storymodengine.client.ui.render.SmeUiRenderer
import net.minecraft.client.gui.screens.Screen
import org.joml.Vector2f
import org.lwjgl.glfw.GLFW
import java.util.IdentityHashMap
import kotlin.math.abs

/**
 * Translates vanilla [net.minecraft.client.gui.screens.Screen] mouse/key callbacks (forwarded by
 * `screen/SmeUiScreen`) into hits against what is on screen.
 *
 * <p>Hit-testing works in each node's own layout space: the pointer goes through the inverse of the node's screen
 * transform (`layout/UiTransforms` — the matrix the renderer draws it with), so rotated, scaled, moved and scrolled
 * nodes take input exactly where they are drawn. A child sticking out of its parent is still reachable, unless the
 * parent clips it when drawn.
 *
 * <p>Popups sit above the screen content, the most recently opened on top. A modal popup shuts off everything beneath
 * it. A click outside a popup dismisses it (when it allows that) and is consumed; a click inside one dismisses only
 * the popups opened after it, such as its submenus.
 *
 * <p><b>Pointer capture.</b> A press goes to the deepest node under the point that has pointer handlers, so a clickable
 * container still receives presses that land on its label. That node then receives the drag and the release wherever
 * the pointer goes until the button is let go, and `onClick` fires on release only if the pointer is still over it.
 * While captured, hover styles stay where they were.
 *
 * <p><b>Focus.</b> A click focuses the nearest focusable node around what was clicked; Tab and Shift+Tab walk the
 * focusable nodes of the topmost popup that has any, otherwise of the screen, in tree order. Keys and typed characters
 * go to the focused node and bubble up through its ancestors until a handler takes them. When a popup closes with
 * focus inside it, focus returns to where it was before the popup opened.
 *
 * <p><b>Disabled</b> nodes still take the pointer — so nothing beneath them reacts — but get no handlers and no focus.
 *
 * <p>The wheel is offered to `onWheel` handlers deepest first, then scrolls the deepest scroll container under the
 * pointer that can still move that way, passing to the next one out when it cannot; a scrollbar takes a press before
 * the content scrolled beneath it.
 */
class SmeUiInputController {

    /** The node a press went to — it receives the drag and the release until the button is let go. */
    private var capture: UiNode? = null
    private var focusedNode: UiNode? = null

    /** For each open popup, what had focus when it opened — given back if the popup closes with focus inside it. */
    private val focusBeforePopup = IdentityHashMap<UiNode, UiNode?>()

    /** The layout pass input is currently routed against. */
    private var frame = -1L

    /** The deepest node under the pointer as of the last frame — what hover events and the item tooltip follow. */
    var hoveredNode: UiNode? = null
        private set

    // Every node on the way down to the hovered/pressed one — they all count as hovered/pressed for state styles.
    private var hoverPath: List<UiNode> = emptyList()
    private var pressPath: List<UiNode> = emptyList()

    /** A scrollbar held down: the container, which bar, and where along the thumb it was grabbed. */
    private class ScrollbarDrag(val node: UiNode, val vertical: Boolean, val grab: Float)

    private var scrollbarDrag: ScrollbarDrag? = null
    private var scrollbarHoverNode: UiNode? = null

    private var rotatingEntity: UiNode? = null
    private var lastPointerX = 0f
    private var lastPointerY = 0f

    private var clickCount = 1
    private var lastPressMillis = 0L
    private var lastPressX = 0f
    private var lastPressY = 0f

    private val scratch = Vector2f()

    /**
     * Where a pointer landed: [path] from the layer's root down to the deepest node, in popup [popupIndex] (-1 for
     * the screen content). [blocked] means a modal popup at [popupIndex] stood between the pointer and anything else.
     */
    private class Hit(val path: List<UiNode>, val popupIndex: Int, val blocked: Boolean)

    /** Forgets the previous screen entirely — focus, a held press, hover — since one controller serves every screen. */
    fun reset() {
        for (node in hoverPath) node.hovered = false
        for (node in pressPath) node.pressed = false
        focusedNode?.let {
            it.focused = false
            it.focusVisible = false
        }
        scrollbarHoverNode?.scrollbarHovered = false
        capture = null
        focusedNode = null
        focusBeforePopup.clear()
        hoveredNode = null
        hoverPath = emptyList()
        pressPath = emptyList()
        scrollbarDrag = null
        scrollbarHoverNode = null
        rotatingEntity = null
        clickCount = 1
        lastPressMillis = 0L
        frame = -1L
    }

    fun mouseClicked(root: UiNode, popups: List<UiNode>, x: Float, y: Float, button: Int): Boolean {
        val hit = hitTest(root, popups, x, y)
        // Stacking order is opening order, so everything opened after the layer that was clicked counts as clicked outside.
        val dismissed = dismissAbove(popups, if (hit.blocked) hit.popupIndex - 1 else hit.popupIndex)
        if (hit.blocked || (dismissed && hit.popupIndex < 0)) {
            return true
        }

        val path = hit.path
        // A scrollbar is drawn over its container's content, so it takes the press before whatever is scrolled beneath it.
        for (index in path.indices.reversed()) {
            if (beginScrollbarDrag(path[index], x, y)) {
                return true
            }
        }

        // Focus goes to the nearest focusable around what was clicked, so clicking a field's text focuses the field. A
        // click on nothing focusable clears focus — except inside a popup, whose menu rows must not take focus away from
        // the control that opened it.
        val focusTarget = path.lastOrNull { isFocusable(it) }
        if (focusTarget != null) {
            setFocus(focusTarget, visible = false)
        } else if (hit.popupIndex < 0) {
            setFocus(null, visible = false)
        }

        val deepest = path.lastOrNull() ?: return false
        // A disabled control swallows the press, so what lies beneath it does not react either.
        if (deepest.style.disabled) {
            return true
        }

        countClick(x, y)
        for (node in pressPath) node.pressed = false
        pressPath = path
        for (node in path) node.pressed = true
        // Pointer handlers go to the deepest node on the path that has any, so pressing a button's label presses the button.
        val target = path.lastOrNull { hasPointerHandlers(it) } ?: deepest
        capture = target
        fireAll(target.handlers.onPress, eventFor(target, x, y, button))

        if (deepest.type == UiNodeType.ENTITY && deepest.entityRotation is UiEntityRotation.Drag) {
            rotatingEntity = deepest
            lastPointerX = x
            lastPointerY = y
        }
        return true
    }

    fun mouseReleased(root: UiNode, popups: List<UiNode>, x: Float, y: Float, button: Int): Boolean {
        val wasDraggingScrollbar = scrollbarDrag != null
        scrollbarDrag = null
        rotatingEntity = null
        for (node in pressPath) node.pressed = false
        pressPath = emptyList()
        val target = capture ?: return wasDraggingScrollbar
        capture = null
        val event = eventFor(target, x, y, button)
        fireAll(target.handlers.onRelease, event)
        // A click is a press and a release on the same node; released somewhere else, the press was abandoned.
        if (event.inside && target.layoutFrame == frame && !target.style.disabled) {
            fireAll(target.handlers.onClick, event)
        }
        return true
    }

    fun mouseDragged(root: UiNode, popups: List<UiNode>, x: Float, y: Float, button: Int): Boolean {
        val bar = scrollbarDrag
        if (bar != null) {
            dragScrollbar(bar, x, y)
            return true
        }
        val entity = rotatingEntity
        if (entity != null) {
            entity.entityYaw += (x - lastPointerX) * ENTITY_DEGREES_PER_UNIT
            entity.entityPitch = (entity.entityPitch + (y - lastPointerY)).coerceIn(-MAX_ENTITY_PITCH, MAX_ENTITY_PITCH)
            lastPointerX = x
            lastPointerY = y
        }
        val target = capture ?: return entity != null
        fireAll(target.handlers.onDrag, eventFor(target, x, y, button))
        return true
    }

    fun mouseScrolled(root: UiNode, popups: List<UiNode>, x: Float, y: Float, delta: Float): Boolean {
        val hit = hitTest(root, popups, x, y)
        if (hit.blocked) {
            return true
        }
        val wheel = UiEvent(x, y, scrollAmount = delta, modifiers = currentModifiers())
        for (index in hit.path.indices.reversed()) {
            val node = hit.path[index]
            if (node.style.disabled) {
                continue
            }
            if (node.handlers.onWheel.any { it(wheel) }) {
                return true
            }
        }
        val amount = -delta * UiScrolling.WHEEL_STEP
        // The same clock the screen stamps frames with, so easing that starts here lines up with the next layout.
        val nowMillis = System.nanoTime() / 1_000_000L
        for (index in hit.path.indices.reversed()) {
            val node = hit.path[index]
            if (!isScrollContainer(node)) {
                continue
            }
            // Shift turns the wheel sideways, and so does a container that can only move sideways.
            val sideways = Screen.hasShiftDown() || (node.scrollRangeY <= 0f && node.scrollRangeX > 0f)
            val moved = if (sideways) {
                UiScrolling.scrollBy(node, amount, 0f, nowMillis)
            } else {
                UiScrolling.scrollBy(node, 0f, amount, nowMillis)
            }
            if (moved) {
                fireAll(node.handlers.onScroll, UiEvent(x, y, scrollAmount = delta))
                return true
            }
        }
        return false
    }

    fun keyPressed(root: UiNode, popups: List<UiNode>, keyCode: Int, modifiers: Int): Boolean {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && escapePopups(popups)) {
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            moveFocus(root, popups, backwards = (modifiers and GLFW.GLFW_MOD_SHIFT) != 0)
            return true
        }
        val node = focusedNode ?: return false
        val event = UiEvent(0f, 0f, key = keyCode, modifiers = modifiers)
        return bubble(node) { current -> current.handlers.onKeyInput.any { it(event) } }
    }

    fun charTyped(root: UiNode, popups: List<UiNode>, codePoint: Char, modifiers: Int): Boolean {
        val node = focusedNode ?: return false
        val event = UiEvent(0f, 0f, modifiers = modifiers, char = codePoint)
        return bubble(node) { current -> current.handlers.onCharInput.any { it(event) } }
    }

    /**
     * Called once per frame right after layout: drops a capture or focus whose node left the screen, gives focus back
     * when a popup that held it closes, and remembers what had focus as new popups open.
     */
    fun afterLayout(popups: List<UiNode>, layoutFrame: Long) {
        frame = layoutFrame
        capture?.let {
            if (it.layoutFrame != frame) {
                capture = null
                for (node in pressPath) node.pressed = false
                pressPath = emptyList()
            }
        }
        val closed = focusBeforePopup.keys.filter { open -> popups.none { it === open } }
        val focused = focusedNode
        if (focused != null && !(focused.layoutFrame == frame && isFocusable(focused))) {
            val restore = closed.firstNotNullOfOrNull { focusBeforePopup[it] }
                ?.takeIf { it.layoutFrame == frame && isFocusable(it) }
            setFocus(restore, visible = focused.focusVisible)
        }
        for (popup in closed) {
            focusBeforePopup.remove(popup)
        }
        for (popup in popups) {
            if (!focusBeforePopup.containsKey(popup)) {
                focusBeforePopup[popup] = focusedNode
            }
        }
    }

    /** The pointer shape for this frame: that of the node being dragged, or else of the node under the pointer. */
    fun cursorShape(): UiCursorShape {
        if (scrollbarDrag != null || scrollbarHoverNode != null) {
            return UiCursorShape.DEFAULT
        }
        val node = capture ?: hoveredNode ?: return UiCursorShape.DEFAULT
        return node.style.cursor
    }

    /** Called once per rendered frame by `screen/SmeUiScreen.render` — hover flags, `onHoverChange`, and [com.dimalab.storymodengine.client.ui.UiEventHandlers.onEnter]/[onExit] on the hover boundary. */
    fun updateHover(root: UiNode, popups: List<UiNode>, x: Float, y: Float) {
        // While a press is held, hover stays with it, the way a browser keeps :hover on an element being dragged.
        if (capture == null) {
            val path = hitTest(root, popups, x, y).path
            val leaving = hoverPath.filter { old -> path.none { it === old } }
            val entering = path.filter { new -> hoverPath.none { it === new } }
            for (node in hoverPath) node.hovered = false
            hoverPath = path
            for (node in path) node.hovered = true
            for (node in leaving) {
                for (handler in node.handlers.onHoverChange) handler(false)
            }
            for (node in entering) {
                for (handler in node.handlers.onHoverChange) handler(true)
            }
        }
        val path = hoverPath

        val barNode = scrollbarDrag?.node ?: path.lastOrNull { scrollbarUnder(it, x, y) }
        if (barNode !== scrollbarHoverNode) {
            scrollbarHoverNode?.scrollbarHovered = false
            barNode?.scrollbarHovered = true
            scrollbarHoverNode = barNode
        }

        val hit = path.lastOrNull()
        if (hit === hoveredNode) {
            hit?.let { fireAll(it.handlers.onHover, UiEvent(x, y)) }
            return
        }
        hoveredNode?.let { fireAll(it.handlers.onExit, UiEvent(x, y)) }
        hit?.let { fireAll(it.handlers.onEnter, UiEvent(x, y)) }
        hoveredNode = hit
    }

    private fun hitTest(root: UiNode, popups: List<UiNode>, x: Float, y: Float): Hit {
        for (index in popups.indices.reversed()) {
            val popup = popups[index]
            val path = hitPath(popup, x, y)
            if (path.isNotEmpty()) {
                return Hit(path, index, blocked = false)
            }
            if (popup.popupModal) {
                return Hit(emptyList(), index, blocked = true)
            }
        }
        return Hit(hitPath(root, x, y), -1, blocked = false)
    }

    /** Dismisses every dismissable popup stacked above [index]; true when any was. */
    private fun dismissAbove(popups: List<UiNode>, index: Int): Boolean {
        var dismissed = false
        for (i in popups.indices.reversed()) {
            if (i <= index) {
                break
            }
            val popup = popups[i]
            val onDismiss = popup.popupOnDismiss
            if (popup.popupDismissOnOutside && onDismiss != null) {
                onDismiss()
                dismissed = true
            }
        }
        return dismissed
    }

    /** Escape closes the topmost popup that can be dismissed; a modal that cannot be swallows it, so the screen does not close beneath it. */
    private fun escapePopups(popups: List<UiNode>): Boolean {
        for (index in popups.indices.reversed()) {
            val popup = popups[index]
            val onDismiss = popup.popupOnDismiss
            if (popup.popupDismissOnOutside && onDismiss != null) {
                onDismiss()
                return true
            }
            if (popup.popupModal) {
                return true
            }
        }
        return false
    }

    // ---- focus ----

    private fun isFocusable(node: UiNode): Boolean {
        val style = node.style
        return style.focusable && !style.disabled && node.layoutRect.width > 0f && node.layoutRect.height > 0f
    }

    private fun setFocus(node: UiNode?, visible: Boolean) {
        val old = focusedNode
        if (node === old) {
            node?.focusVisible = visible
            return
        }
        if (old != null) {
            old.focused = false
            old.focusVisible = false
            for (handler in old.handlers.onUnfocus) handler()
        }
        focusedNode = node
        if (node != null) {
            node.focused = true
            node.focusVisible = visible
            for (handler in node.handlers.onFocus) handler()
        }
    }

    /** Tab order: the focusable nodes of the topmost popup that has any (none past a modal one), else of the screen. */
    private fun moveFocus(root: UiNode, popups: List<UiNode>, backwards: Boolean) {
        var order: List<UiNode>? = null
        for (index in popups.indices.reversed()) {
            val candidates = ArrayList<UiNode>()
            collectFocusable(popups[index], candidates)
            if (candidates.isNotEmpty()) {
                order = candidates
                break
            }
            if (popups[index].popupModal) {
                return
            }
        }
        val resolved = order ?: ArrayList<UiNode>().also { collectFocusable(root, it) }
        if (resolved.isEmpty()) {
            return
        }
        val current = resolved.indexOfFirst { it === focusedNode }
        val next = when {
            current < 0 -> if (backwards) resolved.last() else resolved.first()
            backwards -> resolved[(current - 1 + resolved.size) % resolved.size]
            else -> resolved[(current + 1) % resolved.size]
        }
        setFocus(next, visible = true)
    }

    private fun collectFocusable(node: UiNode, out: MutableList<UiNode>) {
        if (node.layoutFrame != frame || node.style.disabled) {
            return
        }
        if (isFocusable(node)) {
            out.add(node)
        }
        for (child in node.children) {
            // A popup is a focus scope of its own, walked only while it is the topmost one.
            if (child.type != UiNodeType.POPUP) {
                collectFocusable(child, out)
            }
        }
    }

    /** Offers an event to [start] and then each ancestor in turn, stopping at the first that takes it or at a disabled node. */
    private inline fun bubble(start: UiNode, handle: (UiNode) -> Boolean): Boolean {
        var node: UiNode? = start
        while (node != null) {
            if (node.style.disabled) {
                return false
            }
            if (handle(node)) {
                return true
            }
            node = node.parent
        }
        return false
    }

    // ---- scrollbars ----

    private fun isScrollContainer(node: UiNode): Boolean =
        node.style.scrollableVertical || node.style.scrollableHorizontal

    private fun scrollbarUnder(node: UiNode, x: Float, y: Float): Boolean {
        if (!isScrollContainer(node)) {
            return false
        }
        val local = UiTransforms.toLocal(node, x, y, scratch) ?: return false
        val localX = local.x
        val localY = local.y
        return UiScrolling.scrollbars(node).any { it.trackContains(localX, localY) }
    }

    private fun beginScrollbarDrag(node: UiNode, x: Float, y: Float): Boolean {
        if (!isScrollContainer(node)) {
            return false
        }
        val local = UiTransforms.toLocal(node, x, y, scratch) ?: return false
        val localX = local.x
        val localY = local.y
        for (bar in UiScrolling.scrollbars(node)) {
            if (!bar.trackContains(localX, localY)) {
                continue
            }
            val along = bar.along(localX, localY)
            // Grabbing the thumb keeps the pointer at the same spot on it; pressing the track centres the thumb there.
            val grab = if (bar.thumbContains(localX, localY)) along - bar.thumbStart else bar.thumbLength / 2f
            val drag = ScrollbarDrag(node, bar.vertical, grab)
            scrollbarDrag = drag
            dragScrollbar(drag, x, y)
            return true
        }
        return false
    }

    private fun dragScrollbar(drag: ScrollbarDrag, x: Float, y: Float) {
        val node = drag.node
        val bar = UiScrolling.scrollbars(node).firstOrNull { it.vertical == drag.vertical } ?: return
        val local = UiTransforms.toLocal(node, x, y, scratch) ?: return
        val movable = (bar.trackLength - bar.thumbLength).coerceAtLeast(1f)
        val progress = ((bar.along(local.x, local.y) - bar.trackStart - drag.grab) / movable).coerceIn(0f, 1f)
        if (drag.vertical) {
            UiScrolling.jumpTo(node, null, progress * node.scrollRangeY)
        } else {
            UiScrolling.jumpTo(node, progress * node.scrollRangeX, null)
        }
    }

    // ---- events ----

    private fun hasPointerHandlers(node: UiNode): Boolean {
        val handlers = node.handlers
        return handlers.onClick.isNotEmpty() || handlers.onPress.isNotEmpty() ||
                handlers.onRelease.isNotEmpty() || handlers.onDrag.isNotEmpty()
    }

    /** Presses close together in time and place count up to a double and a triple click, then start over. */
    private fun countClick(x: Float, y: Float) {
        val now = System.currentTimeMillis()
        val repeated = now - lastPressMillis <= MULTI_CLICK_MILLIS &&
                abs(x - lastPressX) <= MULTI_CLICK_DISTANCE && abs(y - lastPressY) <= MULTI_CLICK_DISTANCE
        clickCount = if (repeated) clickCount % 3 + 1 else 1
        lastPressMillis = now
        lastPressX = x
        lastPressY = y
    }

    private fun currentModifiers(): Int =
        (if (Screen.hasShiftDown()) GLFW.GLFW_MOD_SHIFT else 0) or
                (if (Screen.hasControlDown()) GLFW.GLFW_MOD_CONTROL else 0) or
                (if (Screen.hasAltDown()) GLFW.GLFW_MOD_ALT else 0)

    private fun eventFor(node: UiNode, x: Float, y: Float, button: Int): UiEvent {
        val rect = node.layoutRect
        val local = UiTransforms.toLocal(node, x, y, scratch)
        val localX = if (local != null) local.x - rect.x else 0f
        val localY = if (local != null) local.y - rect.y else 0f
        val inside = local != null && rect.contains(local.x, local.y)
        return UiEvent(
            x, y, button,
            localX = localX,
            localY = localY,
            modifiers = currentModifiers(),
            clickCount = clickCount,
            inside = inside,
            width = rect.width,
            height = rect.height,
        )
    }

    /**
     * The nodes under the point, from [root] down to the deepest, topmost child at each level (last drawn wins).
     * The last one is what receives events; all of them count as hovered, so a button stays hovered while the
     * cursor is over its label.
     */
    private fun hitPath(root: UiNode, x: Float, y: Float): List<UiNode> {
        val deepestFirst = ArrayList<UiNode>()
        if (!collectHit(root, x, y, deepestFirst)) {
            return emptyList()
        }
        deepestFirst.reverse()
        return deepestFirst
    }

    /** Appends the hit path deepest-first; true when [node] or anything drawn inside it is under the point. */
    private fun collectHit(node: UiNode, x: Float, y: Float, out: ArrayList<UiNode>): Boolean {
        if (node.style.inputTransparent) {
            return false
        }
        val local = UiTransforms.toLocal(node, x, y, scratch) ?: return false
        val inside = node.layoutRect.contains(local.x, local.y)
        if (inside || !SmeUiRenderer.clipsChildren(node)) {
            for (index in node.children.indices.reversed()) {
                val child = node.children[index]
                // Popups are hit-tested as layers of their own, above everything, not where they were composed.
                if (child.type == UiNodeType.POPUP) {
                    continue
                }
                if (collectHit(child, x, y, out)) {
                    out.add(node)
                    return true
                }
            }
        }
        if (inside) {
            out.add(node)
            return true
        }
        return false
    }

    private fun fireAll(handlers: List<(UiEvent) -> Unit>, event: UiEvent) {
        for (handler in handlers) {
            handler(event)
        }
    }

    private companion object {
        const val ENTITY_DEGREES_PER_UNIT = 1.5f
        const val MAX_ENTITY_PITCH = 45f
        const val MULTI_CLICK_MILLIS = 400L
        const val MULTI_CLICK_DISTANCE = 4f
    }
}

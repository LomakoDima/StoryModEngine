package com.dimalab.storymodengine.client.ui.input

import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragController
import com.dimalab.storymodengine.client.ui.UiDragEnd
import com.dimalab.storymodengine.client.ui.UiDragSession
import com.dimalab.storymodengine.client.ui.UiDragStart
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiEvent
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.layout.UiLayoutPipeline
import com.dimalab.storymodengine.client.ui.layout.UiScrolling
import com.dimalab.storymodengine.client.ui.layout.UiTransforms
import com.dimalab.storymodengine.client.ui.render.SmeUiRenderer
import net.minecraft.client.gui.screens.Screen
import org.joml.Vector2f
import org.lwjgl.glfw.GLFW
import java.util.IdentityHashMap
import kotlin.math.abs

class SmeUiInputController {

    private var capture: UiNode? = null
    private var focusedNode: UiNode? = null

    fun editsText(): Boolean {
        val node = focusedNode ?: return false
        fun contains(target: UiNode): Boolean = target.type == UiNodeType.TEXT_EDIT || target.style.textInput || target.children.any { contains(it) }
        return contains(node)
    }

    private val focusBeforePopup = IdentityHashMap<UiNode, UiNode?>()

    private var frame = -1L

    var hoveredNode: UiNode? = null
        private set

    private var hoverPath: List<UiNode> = emptyList()
    private var pressPath: List<UiNode> = emptyList()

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

    val drag = UiDragController()

    private class PendingDrag(val node: UiNode, val x: Float, val y: Float, val button: Int, val modifiers: Int, val localX: Float, val localY: Float)

    private var pendingDrag: PendingDrag? = null

    private class PendingContextMenu(val path: List<UiNode>, val x: Float, val y: Float)

    private var pendingContextMenu: PendingContextMenu? = null
    private var dropTargetNode: UiNode? = null
    private var dragButton = 0

    private class Hit(val path: List<UiNode>, val popupIndex: Int, val blocked: Boolean)

    fun reset() {
        cancelDrag()
        pendingDrag = null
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
        if (drag.session != null) {
            cancelDrag()
            return true
        }
        val hit = hitTest(root, popups, x, y)
        val dismissed = dismissAbove(popups, if (hit.blocked) hit.popupIndex - 1 else hit.popupIndex)
        if (hit.blocked || (dismissed && hit.popupIndex < 0)) {
            return true
        }

        val path = hit.path
        for (index in path.indices.reversed()) {
            if (beginScrollbarDrag(path[index], x, y)) {
                return true
            }
        }

        val focusTarget = path.lastOrNull { isFocusable(it) }
        if (focusTarget != null && focusTarget.style.focusOnPress) {
            setFocus(focusTarget, visible = false)
        } else if (focusTarget != null) {
            setFocus(null, visible = false)
        } else if (hit.popupIndex < 0) {
            setFocus(null, visible = false)
        }

        val deepest = path.lastOrNull() ?: return false
        if (deepest.style.disabled) {
            return true
        }

        pendingContextMenu = null
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && path.any { it.handlers.onContextMenu.isNotEmpty() }) {
            val source = path.indexOfLast { it.handlers.dragSource != null && !it.style.disabled }
            val menuOwner = path.indexOfLast { it.handlers.onContextMenu.isNotEmpty() }
            if (source >= 0 && source >= menuOwner) {
                pendingContextMenu = PendingContextMenu(path, x, y)
            } else if (openContextMenu(path, x, y)) {
                return true
            }
        }

        pendingDrag = path.lastOrNull { it.handlers.dragSource != null && !it.style.disabled }?.let { source ->
            val event = eventFor(source, x, y, button)
            PendingDrag(source, x, y, button, currentModifiers(), event.localX, event.localY)
        }

        countClick(x, y)
        for (node in pressPath) node.pressed = false
        pressPath = path
        for (node in path) node.pressed = true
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
        pendingDrag = null
        val contextMenu = pendingContextMenu
        pendingContextMenu = null
        if (contextMenu != null && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && drag.session == null) {
            for (node in pressPath) node.pressed = false
            pressPath = emptyList()
            capture = null
            openContextMenu(contextMenu.path, contextMenu.x, contextMenu.y)
            return true
        }
        if (drag.session != null) {
            if (button == dragButton) {
                finishDrag(root, popups, x, y, button)
            }
            return true
        }
        val wasDraggingScrollbar = scrollbarDrag != null
        scrollbarDrag = null
        rotatingEntity = null
        for (node in pressPath) node.pressed = false
        pressPath = emptyList()
        val target = capture ?: return wasDraggingScrollbar
        capture = null
        val event = eventFor(target, x, y, button)
        fireAll(target.handlers.onRelease, event)
        if (event.inside && target.layoutFrame == frame && !target.style.disabled) {
            fireAll(target.handlers.onClick, event)
        }
        return true
    }

    fun mouseDragged(root: UiNode, popups: List<UiNode>, x: Float, y: Float, button: Int): Boolean {
        if (drag.session != null) {
            moveDrag(root, popups, x, y)
            return true
        }
        val pending = pendingDrag
        if (pending != null && (abs(x - pending.x) > DRAG_THRESHOLD || abs(y - pending.y) > DRAG_THRESHOLD)) {
            pendingDrag = null
            val spec = pending.node.handlers.dragSource
            val offer = spec?.offer?.invoke(UiDragStart(pending.button, pending.modifiers, pending.localX, pending.localY))
            if (spec != null && offer != null) {
                pendingContextMenu = null
                capture = null
                scrollbarDrag = null
                rotatingEntity = null
                for (node in pressPath) node.pressed = false
                pressPath = emptyList()
                dragButton = pending.button
                drag.session = UiDragSession(offer.payload, offer.preview, spec, x, y)
                moveDrag(root, popups, x, y)
                return true
            }
        }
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
        val nowMillis = System.nanoTime() / 1_000_000L
        for (index in hit.path.indices.reversed()) {
            val node = hit.path[index]
            if (!isScrollContainer(node)) {
                continue
            }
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
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && drag.session != null) {
            cancelDrag()
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && escapePopups(popups)) {
            return true
        }
        if (keyCode == GLFW.GLFW_KEY_TAB && !capturesTab(focusedNode)) {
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
        for (node in UiLayoutPipeline.autoFocusRequests) {
            if (node.layoutFrame == frame && isFocusable(node)) {
                node.autoFocusDone = true
                setFocus(node, visible = true)
            }
        }
    }

    private fun capturesTab(node: UiNode?): Boolean {
        var current = node
        while (current != null) {
            if (current.style.captureTab) return true
            current = current.parent
        }
        return false
    }

    fun cursorShape(): UiCursorShape {
        if (drag.session != null) {
            return UiCursorShape.GRABBING
        }
        if (scrollbarDrag != null || scrollbarHoverNode != null) {
            return UiCursorShape.DEFAULT
        }
        val node = capture ?: hoveredNode ?: return UiCursorShape.DEFAULT
        if (node.style.cursor == UiCursorShape.GRAB && capture === node) {
            return UiCursorShape.GRABBING
        }
        return node.style.cursor
    }

    fun hitPathAt(root: UiNode, popups: List<UiNode>, x: Float, y: Float): List<UiNode> = hitTest(root, popups, x, y).path

    fun updateHover(root: UiNode, popups: List<UiNode>, x: Float, y: Float) {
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
        if (drag.session != null) {
            moveDrag(root, popups, x, y)
            autoScroll(path, x, y)
        }

        val barNode = scrollbarDrag?.node ?: path.lastOrNull { scrollbarUnder(it, x, y) }
        if (barNode !== scrollbarHoverNode) {
            scrollbarHoverNode?.scrollbarHovered = false
            barNode?.scrollbarHovered = true
            scrollbarHoverNode = barNode
        }

        val hit = path.lastOrNull()
        if (hit === hoveredNode) {
            hit?.let { fireAll(it.handlers.onHover, eventFor(it, x, y, 0)) }
            return
        }
        hoveredNode?.let { fireAll(it.handlers.onExit, eventFor(it, x, y, 0)) }
        hit?.let {
            val event = eventFor(it, x, y, 0)
            fireAll(it.handlers.onEnter, event)
            fireAll(it.handlers.onHover, event)
        }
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
            if (child.type != UiNodeType.POPUP) {
                collectFocusable(child, out)
            }
        }
    }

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

    private fun openContextMenu(path: List<UiNode>, x: Float, y: Float): Boolean {
        for (index in path.indices.reversed()) {
            val node = path[index]
            if (node.style.disabled || node.handlers.onContextMenu.isEmpty()) {
                continue
            }
            val event = eventFor(node, x, y, GLFW.GLFW_MOUSE_BUTTON_RIGHT)
            if (node.handlers.onContextMenu.any { it(event) }) {
                return true
            }
        }
        return false
    }

    private fun moveDrag(root: UiNode, popups: List<UiNode>, x: Float, y: Float) {
        val session = drag.session ?: return
        session.pointerX = x
        session.pointerY = y
        val target = hitTest(root, popups, x, y).path.lastOrNull { node ->
            val spec = node.handlers.dropTarget
            spec != null && !node.style.disabled && spec.accepts(session.payload)
        }
        if (target !== dropTargetNode) {
            dropTargetNode?.dragOver = false
            target?.dragOver = true
            dropTargetNode = target
        }
        if (target != null) {
            target.handlers.dropTarget?.onDragOver?.invoke(session.payload, eventFor(target, x, y, dragButton))
        }
    }

    private fun finishDrag(root: UiNode, popups: List<UiNode>, x: Float, y: Float, button: Int) {
        val session = drag.session ?: return
        moveDrag(root, popups, x, y)
        val target = dropTargetNode
        val dropped = target?.handlers?.dropTarget?.onDrop?.invoke(session.payload, eventFor(target, x, y, button)) ?: false
        endDrag(session, dropped)
    }

    private fun cancelDrag() {
        drag.session?.let { endDrag(it, dropped = false) }
    }

    private fun endDrag(session: UiDragSession, dropped: Boolean) {
        dropTargetNode?.dragOver = false
        dropTargetNode = null
        drag.session = null
        session.source.onDragEnd(UiDragEnd(session.payload, dropped))
    }

    private fun autoScroll(path: List<UiNode>, x: Float, y: Float) {
        val container = path.lastOrNull { isScrollContainer(it) } ?: return
        val local = UiTransforms.toLocal(container, x, y, scratch) ?: return
        val rect = container.layoutRect
        fun speed(distanceIn: Float): Float =
            if (distanceIn in 0f..AUTO_SCROLL_EDGE) (1f - distanceIn / AUTO_SCROLL_EDGE) * AUTO_SCROLL_MAX else 0f
        var dy = 0f
        var dx = 0f
        if (container.style.scrollableVertical) {
            dy = speed(local.y - rect.y) * -1f + speed(rect.y + rect.height - local.y)
        }
        if (container.style.scrollableHorizontal) {
            dx = speed(local.x - rect.x) * -1f + speed(rect.x + rect.width - local.x)
        }
        if (dx != 0f || dy != 0f) {
            UiScrolling.jumpTo(
                container,
                if (dx != 0f) container.scrollOffsetX + dx else null,
                if (dy != 0f) container.scrollOffsetY + dy else null,
            )
        }
    }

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

    private fun hasPointerHandlers(node: UiNode): Boolean {
        val handlers = node.handlers
        return handlers.onClick.isNotEmpty() || handlers.onPress.isNotEmpty() ||
                handlers.onRelease.isNotEmpty() || handlers.onDrag.isNotEmpty()
    }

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

    private fun hitPath(root: UiNode, x: Float, y: Float): List<UiNode> {
        val deepestFirst = ArrayList<UiNode>()
        if (!collectHit(root, x, y, deepestFirst)) {
            return emptyList()
        }
        deepestFirst.reverse()
        return deepestFirst
    }

    private fun collectHit(node: UiNode, x: Float, y: Float, out: ArrayList<UiNode>): Boolean {
        if (node.style.inputTransparent) {
            return false
        }
        val local = UiTransforms.toLocal(node, x, y, scratch) ?: return false
        val inside = node.layoutRect.contains(local.x, local.y)
        if (inside || !SmeUiRenderer.clipsChildren(node)) {
            for (index in node.children.indices.reversed()) {
                val child = node.children[index]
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
        const val DRAG_THRESHOLD = 4f
        const val AUTO_SCROLL_EDGE = 16f
        const val AUTO_SCROLL_MAX = 6f
    }
}

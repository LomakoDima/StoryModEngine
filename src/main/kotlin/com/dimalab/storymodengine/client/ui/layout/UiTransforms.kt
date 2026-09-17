package com.dimalab.storymodengine.client.ui.layout

import com.dimalab.storymodengine.client.ui.UiComputedStyle
import com.dimalab.storymodengine.client.ui.UiNode
import com.dimalab.storymodengine.client.ui.UiNodeType
import com.dimalab.storymodengine.client.ui.UiRect
import org.joml.Matrix3x2f
import org.joml.Matrix4f
import org.joml.Vector2f

object UiTransforms {

    private val IDENTITY = Matrix3x2f()

    fun hasTransform(style: UiComputedStyle): Boolean =
        style.translateX != 0f || style.translateY != 0f ||
                style.rotateDegrees != 0f || style.scaleX != 1f || style.scaleY != 1f

    fun applyLocal(style: UiComputedStyle, rect: UiRect, matrix: Matrix3x2f): Matrix3x2f {
        val centerX = rect.x + rect.width / 2f
        val centerY = rect.y + rect.height / 2f
        matrix.translate(centerX + style.translateX, centerY + style.translateY)
        if (style.rotateDegrees != 0f) {
            matrix.rotate(Math.toRadians(style.rotateDegrees.toDouble()).toFloat())
        }
        if (style.scaleX != 1f || style.scaleY != 1f) {
            matrix.scale(style.scaleX, style.scaleY)
        }
        matrix.translate(-centerX, -centerY)
        return matrix
    }

    fun localPose(style: UiComputedStyle, rect: UiRect): Matrix4f {
        val m = applyLocal(style, rect, Matrix3x2f())
        return Matrix4f(
            m.m00, m.m01, 0f, 0f,
            m.m10, m.m11, 0f, 0f,
            0f, 0f, 1f, 0f,
            m.m20, m.m21, 0f, 1f,
        )
    }

    fun updateRoot(root: UiNode) {
        update(root, IDENTITY)
    }

    fun toLocal(node: UiNode, screenX: Float, screenY: Float, dest: Vector2f = Vector2f()): Vector2f? =
        node.inverseScreenTransform()?.transformPosition(screenX, screenY, dest)

    private fun update(node: UiNode, parent: Matrix3x2f) {
        val style = node.style
        val transform = node.screenTransform.set(parent)
        if (hasTransform(style)) {
            applyLocal(style, node.layoutRect, transform)
        }
        node.markTransformChanged()
        node.screenBounds = bounds(transform, node.layoutRect)

        val scrollX = if (style.scrollableHorizontal) node.scrollOffsetX else 0f
        val scrollY = if (style.scrollableVertical) node.scrollOffsetY else 0f
        val childParent = if (scrollX != 0f || scrollY != 0f) Matrix3x2f(transform).translate(-scrollX, -scrollY) else transform
        for (child in node.children) {
            if (child.type == UiNodeType.POPUP) {
                child.popupDefaultAnchor = node.screenBounds
                continue
            }
            update(child, childParent)
        }
    }

    private fun bounds(m: Matrix3x2f, rect: UiRect): UiRect {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (corner in 0 until 4) {
            val pointX = if (corner == 0 || corner == 3) rect.x else rect.x + rect.width
            val pointY = if (corner < 2) rect.y else rect.y + rect.height
            val screenX = m.m00 * pointX + m.m10 * pointY + m.m20
            val screenY = m.m01 * pointX + m.m11 * pointY + m.m21
            minX = minOf(minX, screenX)
            maxX = maxOf(maxX, screenX)
            minY = minOf(minY, screenY)
            maxY = maxOf(maxY, screenY)
        }
        return UiRect(minX, minY, maxX - minX, maxY - minY)
    }
}

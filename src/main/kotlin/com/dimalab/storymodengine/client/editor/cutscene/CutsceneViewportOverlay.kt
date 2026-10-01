package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.api.math.Angles
import com.dimalab.storymodengine.client.editor.gizmo.WorldToScreenProjector
import com.dimalab.storymodengine.client.ui.render.UiPainter
import com.dimalab.storymodengine.client.ui.render.UiPoint
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition
import com.dimalab.storymodengine.common.cinematic.state.CameraState
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.world.phys.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object CutsceneViewportOverlay {

    private const val GHOST_DEPTH = 1.4
    private const val PATH_COLOR = 0xD0F0A63A.toInt()
    private const val PATH_SHADOW = 0x70000000
    private const val KEY_COLOR = 0xFFFFFFFF.toInt()
    private const val GHOST_COLOR = 0xFF5B9BF0.toInt()
    private const val ORIGIN_COLOR = 0xFF6BD68A.toInt()
    private const val FOCUS_COLOR = 0xC0E5C07B.toInt()

    private class Sample(val position: Vec3, val shot: Int)

    private var cachedFor: CutsceneDefinition? = null
    private var samples: List<Sample> = emptyList()

    fun draw(graphics: GuiGraphics) {
        val document = CutsceneEditing.document ?: return
        val session = CutsceneEditing.session ?: return
        val definition = document.compiled ?: return
        if (CutsceneEditing.lookThrough) {
            drawCinematic(graphics, definition)
            return
        }
        if (!CutsceneEditing.showPath) return
        if (cachedFor !== definition) rebuild(definition)
        drawOrigin(graphics, document)
        drawPath(graphics)
        drawKeys(graphics, session)
        CutsceneEditing.stateAt(CutsceneEditing.time())?.let { drawGhost(graphics, it) }
    }

    private fun drawCinematic(graphics: GuiGraphics, definition: CutsceneDefinition) {
        val rect = com.dimalab.storymodengine.client.editor.viewport.EditorViewport.rect
        if (rect.width <= 0f || rect.height <= 0f) return
        val scale = com.dimalab.storymodengine.client.ui.UiScale
        val left = scale.toGui(rect.x).toInt()
        val top = scale.toGui(rect.y).toInt()
        val right = scale.toGui(rect.x + rect.width).toInt()
        val bottom = scale.toGui(rect.y + rect.height).toInt()
        val seconds = CutsceneEditing.time()
        val ticks = seconds * CutsceneEditing.TICKS_PER_SECOND
        val tick = kotlin.math.floor(ticks).toInt()
        val partial = ticks - tick
        val timeline = definition.timeline()
        com.dimalab.storymodengine.client.video.CutsceneVideo.drawGui(graphics, left, top, right, bottom)
        var fadeColor = 0x000000
        var fade = CutsceneEditing.fadeAt(seconds)
        timeline.fades().evaluate(tick, partial).ifPresent { state ->
            if (state.opacity() >= fade) {
                fade = state.opacity()
                fadeColor = state.rgbColor()
            }
        }
        if (fade > 0.004f) {
            val alpha = (fade.coerceIn(0f, 1f) * 255f).toInt()
            graphics.fill(left, top, right, bottom, (alpha shl 24) or (fadeColor and 0xFFFFFF))
        }
        val subtitle = timeline.subtitles().evaluate(tick, partial).orElse(null) ?: return
        val opacity = subtitle.opacityAt(tick)
        if (opacity <= 0.03f) return
        val font = Minecraft.getInstance().font
        val text = if (subtitle.speaker().isNullOrBlank()) subtitle.text() else "${subtitle.speaker()}: ${subtitle.text()}"
        val lines = font.split(net.minecraft.network.chat.Component.literal(text), (right - left - 40).coerceAtLeast(60))
        val lineHeight = font.lineHeight + 2
        val blockHeight = lines.size * lineHeight
        val y0 = if (subtitle.position() == com.dimalab.storymodengine.common.cinematic.state.Subtitle.Position.TOP) {
            top + 16
        } else {
            bottom - 24 - blockHeight
        }
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceAtLeast(8)
        val widest = lines.maxOfOrNull { font.width(it) } ?: 0
        val centre = (left + right) / 2
        graphics.fill(centre - widest / 2 - 6, y0 - 4, centre + widest / 2 + 6, y0 + blockHeight + 2, ((alpha * 0x90 / 255) shl 24))
        for ((index, line) in lines.withIndex()) {
            val width = font.width(line)
            graphics.drawString(font, line, centre - width / 2, y0 + index * lineHeight, (alpha shl 24) or (subtitle.rgbColor() and 0xFFFFFF), true)
        }
    }

    private fun rebuild(definition: CutsceneDefinition) {
        cachedFor = definition
        val list = ArrayList<Sample>()
        val ticks = definition.timeline().durationTicks()
        val shots = definition.timeline().shots()
        for (tick in 0..ticks) {
            val seconds = tick / CutsceneEditing.TICKS_PER_SECOND
            val state = CutsceneEditing.stateAt(seconds) ?: continue
            val shot = definition.timeline().activeShot(tick)
            list += Sample(vec(state), shots.indexOf(shot))
        }
        samples = list
    }

    private fun drawPath(graphics: GuiGraphics) {
        if (samples.size < 2) return
        var run = ArrayList<UiPoint>()
        var shot = samples.first().shot
        fun flush() {
            if (run.size >= 2) {
                UiPainter.polyline(graphics, run, 3f, PATH_SHADOW)
                UiPainter.polyline(graphics, run, 1.5f, if (shot % 2 == 0) PATH_COLOR else GHOST_COLOR)
            }
            run = ArrayList()
        }
        for (sample in samples) {
            val point = project(sample.position)
            if (point == null || sample.shot != shot) {
                flush()
                shot = sample.shot
                if (point == null) continue
            }
            run += point
        }
        flush()
    }

    private fun drawKeys(graphics: GuiGraphics, session: CutsceneSession) {
        for (index in 0 until session.shotCount()) {
            for (time in session.keyTimes(index)) {
                val state = CutsceneEditing.stateAt(time) ?: continue
                val point = project(vec(state)) ?: continue
                val size = if (index == session.selectedShot) 3.5f else 2.5f
                diamond(graphics, point, size + 1f, PATH_SHADOW)
                diamond(graphics, point, size, KEY_COLOR)
            }
        }
    }

    private fun drawOrigin(graphics: GuiGraphics, document: CutsceneDocument) {
        val frame = document.frame()
        val center = Vec3(frame.x().toDouble(), frame.y().toDouble(), frame.z().toDouble())
        val radians = Math.toRadians(frame.yaw().toDouble())
        val forward = Vec3(-sin(radians), 0.0, cos(radians))
        val right = Vec3(-forward.z, 0.0, forward.x)
        val arrow = listOf(
            center.add(right.scale(0.35)),
            center.add(forward.scale(0.9)),
            center.subtract(right.scale(0.35)),
        ).mapNotNull { project(it) }
        if (arrow.size == 3) UiPainter.polyline(graphics, arrow, 1.5f, ORIGIN_COLOR, true)
        val cross = listOf(
            listOf(center.subtract(right.scale(0.5)), center.add(right.scale(0.5))),
            listOf(center.add(0.0, -0.5, 0.0), center.add(0.0, 0.5, 0.0)),
        ).mapNotNull { pair -> pair.map { project(it) ?: return@mapNotNull null } }
        UiPainter.strokes(graphics, cross, 1f, ORIGIN_COLOR)
    }

    private fun drawGhost(graphics: GuiGraphics, state: CameraState) {
        val yawPitch = Angles.toYawPitch(state.rotation())
        val eye = vec(state)
        val forward = Vec3.directionFromRotation(yawPitch[1], yawPitch[0])
        var right = forward.cross(Vec3(0.0, 1.0, 0.0))
        right = if (right.lengthSqr() < 1e-6) Vec3(1.0, 0.0, 0.0) else right.normalize()
        var up = right.cross(forward).normalize()
        val roll = Math.toRadians(state.roll().toDouble())
        val rolledRight = right.scale(cos(roll)).add(up.scale(sin(roll)))
        up = up.scale(cos(roll)).subtract(right.scale(sin(roll)))
        right = rolledRight
        val window = Minecraft.getInstance().window
        val aspect = window.width.toDouble() / window.height.coerceAtLeast(1).toDouble()
        val halfHeight = tan(Math.toRadians(state.fov().toDouble()) / 2.0) * GHOST_DEPTH
        val halfWidth = halfHeight * aspect
        val center = eye.add(forward.scale(GHOST_DEPTH))
        val corners = listOf(
            center.add(right.scale(-halfWidth)).add(up.scale(halfHeight)),
            center.add(right.scale(halfWidth)).add(up.scale(halfHeight)),
            center.add(right.scale(halfWidth)).add(up.scale(-halfHeight)),
            center.add(right.scale(-halfWidth)).add(up.scale(-halfHeight)),
        )
        drawFocus(graphics, eye, forward, right, up, halfHeight / GHOST_DEPTH, aspect)
        val eyePoint = project(eye) ?: return
        val projected = corners.map { project(it) ?: return }
        UiPainter.strokes(graphics, projected.map { listOf(eyePoint, it) }, 1.2f, GHOST_COLOR)
        UiPainter.polyline(graphics, projected, 1.5f, GHOST_COLOR, true)
        val top = center.add(up.scale(halfHeight * 1.35))
        val topPoint = project(top) ?: return
        UiPainter.polygon(graphics, listOf(projected[0], topPoint, projected[1]), 0x805B9BF0.toInt())
    }

    private fun drawFocus(graphics: GuiGraphics, eye: Vec3, forward: Vec3, right: Vec3, up: Vec3, slope: Double, aspect: Double) {
        val focus = CutsceneEditing.focusAt(CutsceneEditing.time()) ?: return
        if (focus.auto || focus.strength <= 0.002f) return
        val depth = focus.distance.toDouble()
        val halfHeight = slope * depth
        val halfWidth = halfHeight * aspect
        val center = eye.add(forward.scale(depth))
        val corners = listOf(
            center.add(right.scale(-halfWidth)).add(up.scale(halfHeight)),
            center.add(right.scale(halfWidth)).add(up.scale(halfHeight)),
            center.add(right.scale(halfWidth)).add(up.scale(-halfHeight)),
            center.add(right.scale(-halfWidth)).add(up.scale(-halfHeight)),
        )
        val projected = corners.map { project(it) ?: return }
        UiPainter.polyline(graphics, projected, 1.2f, FOCUS_COLOR, true)
        project(center)?.let { diamond(graphics, it, 3.5f, FOCUS_COLOR) }
    }

    private fun diamond(graphics: GuiGraphics, point: UiPoint, radius: Float, color: Int) {
        UiPainter.polygon(
            graphics,
            listOf(
                UiPoint(point.x, point.y - radius),
                UiPoint(point.x + radius, point.y),
                UiPoint(point.x, point.y + radius),
                UiPoint(point.x - radius, point.y),
            ),
            color,
        )
    }

    private fun vec(state: CameraState): Vec3 =
        Vec3(state.position().x.toDouble(), state.position().y.toDouble(), state.position().z.toDouble())

    private fun project(world: Vec3): UiPoint? {
        val point = WorldToScreenProjector.project(world)
        if (!point.onScreen || point.x < -4000f || point.x > 8000f || point.y < -4000f || point.y > 8000f) return null
        return UiPoint(point.x, point.y)
    }
}

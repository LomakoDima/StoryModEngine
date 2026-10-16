package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.RenderType
import net.minecraft.world.phys.Vec3
import org.joml.Matrix3f
import org.joml.Matrix4f
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object NpcOverlay {

    private const val PATROL = 0xFFF0B84A.toInt()
    private const val HOME = 0xFF5FB3FF.toInt()
    private const val WANDER = 0xFF7FD67F.toInt()
    private const val SEGMENTS = 48

    @JvmStatic
    fun render(poseStack: PoseStack, camera: Vec3) {
        val npcs = EditorWorldOps.selectedEntities().filterIsInstance<NpcEntity>()
        if (npcs.isEmpty()) return
        val buffers = Minecraft.getInstance().renderBuffers().bufferSource()
        val consumer = buffers.getBuffer(RenderType.lines())
        poseStack.pushPose()
        poseStack.translate(-camera.x, -camera.y, -camera.z)
        val pose = poseStack.last().pose()
        val normal = poseStack.last().normal()
        for (npc in npcs) {
            val behavior = behaviorOf(npc) ?: continue
            val home = npc.home()
            val cx = home.x + 0.5
            val cy = home.y + 0.05
            val cz = home.z + 0.5
            if (behavior.stayHome().enabled()) circle(consumer, pose, normal, cx, cy, cz, behavior.stayHome().radius().toDouble(), HOME)
            if (behavior.wander().enabled() && behavior.wander().radius() > 0f) {
                circle(consumer, pose, normal, cx, cy + 0.02, cz, behavior.wander().radius().toDouble(), WANDER)
            }
            line(consumer, pose, normal, cx, cy, cz, cx, cy + 1.2, cz, HOME)
            val patrol = behavior.patrol()
            if (patrol.enabled() && patrol.points().isNotEmpty()) {
                val points = patrol.points().map { Vec3(cx + it.x(), home.y + it.y() + 0.1, cz + it.z()) }
                for (i in points.indices) {
                    val a = points[i]
                    if (i + 1 < points.size) {
                        val b = points[i + 1]
                        line(consumer, pose, normal, a.x, a.y, a.z, b.x, b.y, b.z, PATROL)
                    } else if (patrol.loop() && points.size > 2) {
                        val b = points[0]
                        line(consumer, pose, normal, a.x, a.y, a.z, b.x, b.y, b.z, PATROL)
                    }
                    line(consumer, pose, normal, a.x, a.y, a.z, a.x, a.y + 0.8, a.z, PATROL)
                }
            }
        }
        poseStack.popPose()
        buffers.endBatch(RenderType.lines())
    }

    private fun behaviorOf(npc: NpcEntity): NpcTemplate.Behavior? {
        val id = npc.templateId() ?: return null
        val template = NpcTemplates.get(id) ?: return null
        return template.withOverrides(npc.overrides()).behavior()
    }

    private fun circle(consumer: VertexConsumer, pose: Matrix4f, normal: Matrix3f, x: Double, y: Double, z: Double, radius: Double, color: Int) {
        for (i in 0 until SEGMENTS) {
            val a0 = Math.PI * 2.0 * i / SEGMENTS
            val a1 = Math.PI * 2.0 * (i + 1) / SEGMENTS
            line(consumer, pose, normal, x + cos(a0) * radius, y, z + sin(a0) * radius, x + cos(a1) * radius, y, z + sin(a1) * radius, color)
        }
    }

    private fun line(consumer: VertexConsumer, pose: Matrix4f, normal: Matrix3f, x1: Double, y1: Double, z1: Double, x2: Double, y2: Double, z2: Double, color: Int) {
        var nx = (x2 - x1).toFloat()
        var ny = (y2 - y1).toFloat()
        var nz = (z2 - z1).toFloat()
        val length = sqrt(nx * nx + ny * ny + nz * nz)
        if (length < 1.0e-4f) return
        nx /= length
        ny /= length
        nz /= length
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        consumer.vertex(pose, x1.toFloat(), y1.toFloat(), z1.toFloat()).color(r, g, b, 255).normal(normal, nx, ny, nz).endVertex()
        consumer.vertex(pose, x2.toFloat(), y2.toFloat(), z2.toFloat()).color(r, g, b, 255).normal(normal, nx, ny, nz).endVertex()
    }
}

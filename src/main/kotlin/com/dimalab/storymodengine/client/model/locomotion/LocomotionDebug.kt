package com.dimalab.storymodengine.client.model.locomotion

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.RenderType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
import org.joml.Matrix3f
import org.joml.Matrix4f
import org.joml.Vector3d
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object LocomotionDebug {

    private const val VELOCITY = 0xFFFFD84A.toInt()
    private const val FACING = 0xFF5FB3FF.toInt()
    private const val FOOT = 0xFF7FD67F.toInt()
    private const val LOCK = 0xFFFF5F5F.toInt()
    private const val TEXT = 0xFFE8E8E8.toInt()

    @JvmStatic
    var enabled = false

    private val tracked = WeakHashMap<LivingEntity, LocomotionState>()

    fun track(entity: LivingEntity, state: LocomotionState) {
        tracked[entity] = state
    }

    @JvmStatic
    fun renderWorld(poseStack: PoseStack, camera: Vec3) {
        if (!enabled || tracked.isEmpty()) return
        val buffers = Minecraft.getInstance().renderBuffers().bufferSource()
        val consumer = buffers.getBuffer(RenderType.lines())
        poseStack.pushPose()
        poseStack.translate(-camera.x, -camera.y, -camera.z)
        val pose = poseStack.last().pose()
        val normal = poseStack.last().normal()
        for ((entity, state) in tracked) {
            if (!entity.isAlive || !state.enabled) continue
            val x = state.posX
            val y = state.posY + 0.05
            val z = state.posZ
            line(consumer, pose, normal, x, y, z, x + state.velocityXValue * 0.25, y, z + state.velocityZValue * 0.25, VELOCITY)
            val yaw = Math.toRadians(entity.yBodyRot.toDouble())
            line(consumer, pose, normal, x, y + 0.02, z, x - sin(yaw) * 0.6, y + 0.02, z + cos(yaw) * 0.6, FACING)
            for (i in 0..1) {
                cross(consumer, pose, normal, state.footTargets[i], FOOT)
                if (state.footLocked[i]) cross(consumer, pose, normal, state.footLocks[i], LOCK)
            }
        }
        poseStack.popPose()
        buffers.endBatch(RenderType.lines())
    }

    @JvmStatic
    fun renderHud(graphics: GuiGraphics) {
        if (!enabled) return
        val player = Minecraft.getInstance().player ?: return
        val state = tracked[player] ?: return
        val font = Minecraft.getInstance().font
        val lines = listOf(
            "ALS: ${state.stateName}  weight ${fmt(state.weight)}",
            "speed ${fmt(state.speed)}  dir ${fmt(state.direction)}  cardinal ${fmt(state.cardinalBlend)}  warp ${fmt(state.warpAngle)}",
            "gait ${state.gait}  mode ${state.rotationMode}  input ${state.hasInput}  moving ${state.moving}",
            "start ${fmt(state.startDistance)}  stop ${fmt(state.stopDistance)}  pivot ${fmt(state.pivot)}",
            "air ${state.inAir} ${fmt(state.airTime)}  land ${fmt(state.landPhase)} / ${fmt(state.landStrength)}",
            "turn ${fmt(state.turnPhase)} ${fmt(state.turnAngle)}  mantle ${fmt(state.mantlePhase)} type ${state.mantleType}",
            "lean ${fmt(state.leanForward)} ${fmt(state.leanSide)}  head ${fmt(state.headYaw)}",
        )
        var y = 4
        for (text in lines) {
            graphics.drawString(font, text, 4, y, TEXT, true)
            y += 10
        }
    }

    @JvmStatic
    fun clear() {
        tracked.clear()
    }

    private fun fmt(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

    private fun cross(consumer: VertexConsumer, pose: Matrix4f, normal: Matrix3f, at: Vector3d, color: Int) {
        val size = 0.06
        line(consumer, pose, normal, at.x - size, at.y + 0.01, at.z, at.x + size, at.y + 0.01, at.z, color)
        line(consumer, pose, normal, at.x, at.y + 0.01, at.z - size, at.x, at.y + 0.01, at.z + size, color)
        line(consumer, pose, normal, at.x, at.y, at.z, at.x, at.y + size * 2, at.z, color)
    }

    private fun line(consumer: VertexConsumer, pose: Matrix4f, normal: Matrix3f, x1: Double, y1: Double, z1: Double,
                     x2: Double, y2: Double, z2: Double, color: Int) {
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

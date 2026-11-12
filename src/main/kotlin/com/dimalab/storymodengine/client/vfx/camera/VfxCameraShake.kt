package com.dimalab.storymodengine.client.vfx.camera

import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import net.minecraft.client.Minecraft
import kotlin.math.sin
import kotlin.math.sqrt

object VfxCameraShake {

    var enabled = true

    private val point = FloatArray(3)
    var yaw = 0f
        private set
    var pitch = 0f
        private set
    var roll = 0f
        private set

    fun update(partial: Float) {
        yaw = 0f
        pitch = 0f
        roll = 0f
        if (!enabled) return
        val minecraft = Minecraft.getInstance()
        val camera = minecraft.gameRenderer.mainCamera
        val position = camera.position
        val effects = VfxSimulator.effects()
        if (effects.isEmpty()) return
        for (effect in effects) {
            if (!effect.alive) continue
            for (node in effect.effect.nodes) {
                val def = node.shake ?: continue
                if (!node.enabled) continue
                effect.transforms.originOf(node.index, point)
                val dx = effect.originX + point[0] - position.x
                val dy = effect.originY + point[1] - position.y
                val dz = effect.originZ + point[2] - position.z
                val distance = sqrt(dx * dx + dy * dy + dz * dz).toFloat()
                if (distance > def.radius) continue
                val falloff = 1f - distance / def.radius
                val amplitude = def.amplitude * falloff * falloff * effect.transforms.alphaOf(node.index)
                if (amplitude <= 0.001f) continue
                val t = (effect.time + partial * VfxSimulator.STEP) * def.frequency
                if (def.yaw) yaw += sin(t * 1.07f) * amplitude
                if (def.pitch) pitch += sin(t * 1.31f + 1.7f) * amplitude
                if (def.roll) roll += sin(t * 0.83f + 3.1f) * amplitude
            }
        }
    }
}

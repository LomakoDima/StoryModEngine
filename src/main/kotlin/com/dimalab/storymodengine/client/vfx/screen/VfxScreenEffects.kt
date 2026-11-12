package com.dimalab.storymodengine.client.vfx.screen

import com.dimalab.storymodengine.client.postfx.PostFxRequest
import com.dimalab.storymodengine.client.postfx.PostFxStack
import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import com.dimalab.storymodengine.client.vfx.sim.VfxSimulator
import net.minecraft.client.Minecraft
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

object VfxScreenEffects {

    var enabled = true

    private val point = FloatArray(3)
    private var installed = false

    fun install() {
        if (installed) return
        installed = true
        PostFxStack.addProducer(Runnable { collect() })
    }

    fun collect() {
        if (!enabled) return
        val camera = Minecraft.getInstance().gameRenderer.mainCamera
        val position = camera.position
        collectFrom(VfxSimulator.effects(), position.x, position.y, position.z) { PostFxStack.request(it) }
    }

    fun collectFrom(
        instances: List<EffectInstance>,
        eyeX: Double,
        eyeY: Double,
        eyeZ: Double,
        sink: (PostFxRequest) -> Unit,
    ) {
        for (effect in instances) {
            if (!effect.alive) continue
            for (node in effect.effect.nodes) {
                val def = node.screen ?: continue
                if (!node.enabled) continue
                effect.transforms.originOf(node.index, point)
                val dx = effect.originX + point[0] - eyeX
                val dy = effect.originY + point[1] - eyeY
                val dz = effect.originZ + point[2] - eyeZ
                val distance = sqrt(dx * dx + dy * dy + dz * dz).toFloat()
                if (distance > def.radius) continue
                var strength = def.strength * (1f - distance / def.radius) * effect.transforms.alphaOf(node.index)
                if (def.fade > 0f) {
                    val age = effect.time
                    val life = effect.lifetimeLimit
                    if (life > 0f) {
                        val remaining = (life - age) / (life * def.fade).coerceAtLeast(0.01f)
                        strength *= remaining.coerceIn(0f, 1f)
                    }
                }
                if (def.effect == "flash") {
                    strength *= abs(sin(effect.time * 12f))
                }
                if (strength <= 0.002f) continue
                sink(PostFxRequest(def.effect, strength.coerceIn(0f, 1f), def.params, 0, def.argb))
            }
        }
    }
}

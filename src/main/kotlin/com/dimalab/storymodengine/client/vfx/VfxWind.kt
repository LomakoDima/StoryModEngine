package com.dimalab.storymodengine.client.vfx

import com.dimalab.storymodengine.client.vfx.sim.ValueNoise
import net.minecraft.client.Minecraft
import kotlin.math.cos
import kotlin.math.sin

object VfxWind {

    var angle = 0f
        private set
    var strength = 0f
        private set
    var gust = 0.3f
        private set

    val dirX: Float get() = -sin(Math.toRadians(angle.toDouble())).toFloat()
    val dirZ: Float get() = cos(Math.toRadians(angle.toDouble())).toFloat()

    @JvmStatic
    fun set(angle: Float, strength: Float, gust: Float) {
        this.angle = angle
        this.strength = strength.coerceAtLeast(0f)
        this.gust = gust.coerceIn(0f, 1f)
    }

    fun reset() {
        set(0f, 0f, 0.3f)
    }

    fun current(time: Float, weather: Float): Float {
        val level = Minecraft.getInstance()?.level
        var s = strength
        if (level != null && weather != 0f) {
            s *= 1f + weather * (level.getRainLevel(1f) + level.getThunderLevel(1f))
        }
        return s * (1f + gust * (ValueNoise.sample(time * 0.35f, 7.3f, 1.9f) * 2f - 1f))
    }
}

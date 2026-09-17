package com.dimalab.storymodengine.client.ui.particles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.position
import com.dimalab.storymodengine.client.ui.size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

sealed interface UiParticleShape {
    data object Circle : UiParticleShape
    data object Square : UiParticleShape
    data object Spark : UiParticleShape
    data class Texture(val source: String) : UiParticleShape
}

sealed interface UiEmitShape {
    data object Point : UiEmitShape
    data class Rect(val width: Float, val height: Float) : UiEmitShape
    data class Circle(val radius: Float, val edgeOnly: Boolean = false) : UiEmitShape
}

data class UiParticleConfig(
    val shape: UiParticleShape = UiParticleShape.Circle,
    val lifetimeMin: Float = 0.6f,
    val lifetimeMax: Float = 1.2f,
    val speedMin: Float = 20f,
    val speedMax: Float = 60f,
    val direction: Float = -90f,
    val spread: Float = 360f,
    val gravityX: Float = 0f,
    val gravityY: Float = 0f,
    val drag: Float = 0f,
    val sizeStart: Float = 3f,
    val sizeEnd: Float = 0f,
    val colorStart: Int = 0xFFFFFFFF.toInt(),
    val colorEnd: Int = 0x00FFFFFF,
    val fadeIn: Float = 0f,
    val fadeOut: Float = 0.3f,
    val spinMin: Float = 0f,
    val spinMax: Float = 0f,
    val emitShape: UiEmitShape = UiEmitShape.Point,
    val rate: Float = 0f,
    val maxParticles: Int = 512,
)

class UiParticleEmitter(config: UiParticleConfig) {

    var config: UiParticleConfig = config
        set(value) {
            field = value
            ensureCapacity(value.maxParticles)
        }

    var emitting: Boolean = false
    var emitX: Float = Float.NaN
    var emitY: Float = Float.NaN

    var liveCount: Int = 0
        private set

    private var capacity = 0
    private var x = FloatArray(0)
    private var y = FloatArray(0)
    private var vx = FloatArray(0)
    private var vy = FloatArray(0)
    private var age = FloatArray(0)
    private var life = FloatArray(0)
    private var angle = FloatArray(0)
    private var spin = FloatArray(0)
    private var carry = 0f
    private val random = Random(System.nanoTime())
    private var pendingBursts = ArrayList<FloatArray>()

    init {
        ensureCapacity(config.maxParticles)
    }

    private fun ensureCapacity(size: Int) {
        if (size == capacity) return
        fun FloatArray.resized() = copyOf(size)
        x = x.resized(); y = y.resized(); vx = vx.resized(); vy = vy.resized()
        age = age.resized(); life = life.resized(); angle = angle.resized(); spin = spin.resized()
        capacity = size
        liveCount = liveCount.coerceAtMost(size)
    }

    fun burst(count: Int, atX: Float, atY: Float) {
        pendingBursts += floatArrayOf(count.toFloat(), atX, atY)
    }

    fun burstCentered(count: Int) {
        pendingBursts += floatArrayOf(count.toFloat(), Float.NaN, Float.NaN)
    }

    fun clear() {
        liveCount = 0
        pendingBursts.clear()
    }

    private fun spawn(atX: Float, atY: Float) {
        if (liveCount >= capacity) return
        val c = config
        val i = liveCount++
        var ox = 0f
        var oy = 0f
        when (val shape = c.emitShape) {
            UiEmitShape.Point -> Unit
            is UiEmitShape.Rect -> {
                ox = (random.nextFloat() - 0.5f) * shape.width
                oy = (random.nextFloat() - 0.5f) * shape.height
            }
            is UiEmitShape.Circle -> {
                val a = random.nextFloat() * 2f * PI.toFloat()
                val r = if (shape.edgeOnly) shape.radius else shape.radius * sqrt(random.nextFloat())
                ox = cos(a) * r
                oy = sin(a) * r
            }
        }
        x[i] = atX + ox
        y[i] = atY + oy
        val heading = Math.toRadians((c.direction + (random.nextFloat() - 0.5f) * c.spread).toDouble())
        val speed = c.speedMin + random.nextFloat() * (c.speedMax - c.speedMin)
        vx[i] = cos(heading).toFloat() * speed
        vy[i] = sin(heading).toFloat() * speed
        age[i] = 0f
        life[i] = (c.lifetimeMin + random.nextFloat() * (c.lifetimeMax - c.lifetimeMin)).coerceAtLeast(0.01f)
        angle[i] = random.nextFloat() * 360f
        spin[i] = c.spinMin + random.nextFloat() * (c.spinMax - c.spinMin)
    }

    fun update(dt: Float, width: Float, height: Float) {
        val c = config
        val centerX = if (emitX.isNaN()) width / 2f else emitX
        val centerY = if (emitY.isNaN()) height / 2f else emitY
        if (pendingBursts.isNotEmpty()) {
            for (burst in pendingBursts) {
                val bx = if (burst[1].isNaN()) width / 2f else burst[1]
                val by = if (burst[2].isNaN()) height / 2f else burst[2]
                repeat(burst[0].toInt()) { spawn(bx, by) }
            }
            pendingBursts.clear()
        }
        if (emitting && c.rate > 0f) {
            carry += c.rate * dt
            while (carry >= 1f) {
                spawn(centerX, centerY)
                carry -= 1f
            }
        } else {
            carry = 0f
        }
        val damping = if (c.drag > 0f) (1f - c.drag * dt).coerceIn(0f, 1f) else 1f
        var i = 0
        while (i < liveCount) {
            age[i] += dt
            if (age[i] >= life[i]) {
                val last = --liveCount
                x[i] = x[last]; y[i] = y[last]; vx[i] = vx[last]; vy[i] = vy[last]
                age[i] = age[last]; life[i] = life[last]; angle[i] = angle[last]; spin[i] = spin[last]
                continue
            }
            vx[i] = (vx[i] + c.gravityX * dt) * damping
            vy[i] = (vy[i] + c.gravityY * dt) * damping
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            angle[i] += spin[i] * dt
            i++
        }
    }

    fun draw(canvas: UiCanvas) {
        val c = config
        for (i in 0 until liveCount) {
            val t = age[i] / life[i]
            val size = c.sizeStart + (c.sizeEnd - c.sizeStart) * t
            if (size <= 0.05f) continue
            var color = UiCanvas.mix(c.colorStart, c.colorEnd, t)
            val fadeInFactor = if (c.fadeIn > 0f) (age[i] / (c.fadeIn * life[i])).coerceIn(0f, 1f) else 1f
            val remaining = life[i] - age[i]
            val fadeOutFactor = if (c.fadeOut > 0f) (remaining / (c.fadeOut * life[i])).coerceIn(0f, 1f) else 1f
            color = UiCanvas.withAlphaFraction(color, fadeInFactor * fadeOutFactor)
            if ((color ushr 24) < 2) continue
            val half = size / 2f
            when (val shape = c.shape) {
                UiParticleShape.Circle -> canvas.circle(x[i], y[i], half, color)
                UiParticleShape.Square -> canvas.withTransform(x[i], y[i], angle[i]) { rect(-half, -half, size, size, color, radius = size * 0.15f) }
                UiParticleShape.Spark -> {
                    val speed = sqrt(vx[i] * vx[i] + vy[i] * vy[i]).coerceAtLeast(0.001f)
                    val length = size * 2f + speed * 0.05f
                    canvas.line(x[i] - vx[i] / speed * length / 2f, y[i] - vy[i] / speed * length / 2f, x[i] + vx[i] / speed * length / 2f, y[i] + vy[i] / speed * length / 2f, half, color)
                }
                is UiParticleShape.Texture -> canvas.withTransform(x[i], y[i], angle[i]) { image(shape.source, -half, -half, size, size, color) }
            }
        }
    }
}

@Composable
fun rememberParticleEmitter(config: UiParticleConfig): UiParticleEmitter = remember { UiParticleEmitter(config) }

@Composable
fun ParticleLayer(emitter: UiParticleEmitter, modifier: Modifier = Modifier) {
    Canvas(
        modifier = Modifier
            .position(0f, 0f)
            .size(UiLength.Percent(100f), UiLength.Percent(100f))
            .inputTransparent()
            .then(modifier),
    ) {
        emitter.update(deltaSeconds, width, height)
        emitter.draw(this)
    }
}

object UiParticlePresets {
    val sparkles = UiParticleConfig(
        shape = UiParticleShape.Spark, lifetimeMin = 0.4f, lifetimeMax = 0.9f, speedMin = 40f, speedMax = 110f,
        drag = 2.5f, sizeStart = 2.5f, sizeEnd = 0.5f, colorStart = 0xFFFFF2A8.toInt(), colorEnd = 0x00FFB020,
        emitShape = UiEmitShape.Circle(4f),
    )
    val confetti = UiParticleConfig(
        shape = UiParticleShape.Square, lifetimeMin = 1.4f, lifetimeMax = 2.4f, speedMin = 60f, speedMax = 140f,
        direction = -90f, spread = 110f, gravityY = 160f, drag = 1.2f, sizeStart = 4f, sizeEnd = 3f,
        colorStart = 0xFFFF5577.toInt(), colorEnd = 0xFF55AAFF.toInt(), fadeOut = 0.25f, spinMin = -360f, spinMax = 360f,
    )
    val embers = UiParticleConfig(
        shape = UiParticleShape.Circle, lifetimeMin = 1.2f, lifetimeMax = 2.6f, speedMin = 8f, speedMax = 26f,
        direction = -90f, spread = 50f, gravityY = -10f, sizeStart = 2.5f, sizeEnd = 0.5f,
        colorStart = 0xFFFFC04D.toInt(), colorEnd = 0x00FF3A00, fadeIn = 0.1f, fadeOut = 0.5f,
        emitShape = UiEmitShape.Rect(120f, 6f), rate = 24f,
    )
    val dust = UiParticleConfig(
        shape = UiParticleShape.Circle, lifetimeMin = 2f, lifetimeMax = 4f, speedMin = 2f, speedMax = 8f,
        spread = 360f, sizeStart = 1.5f, sizeEnd = 1.5f, colorStart = 0x80FFFFFF.toInt(), colorEnd = 0x00FFFFFF,
        fadeIn = 0.3f, fadeOut = 0.4f, emitShape = UiEmitShape.Rect(200f, 120f), rate = 10f,
    )
    val rewardBurst = UiParticleConfig(
        shape = UiParticleShape.Circle, lifetimeMin = 0.5f, lifetimeMax = 1f, speedMin = 70f, speedMax = 150f,
        drag = 3f, sizeStart = 4f, sizeEnd = 0f, colorStart = 0xFF7CFFB2.toInt(), colorEnd = 0x0000C8FF,
        emitShape = UiEmitShape.Circle(10f, edgeOnly = true),
    )
}

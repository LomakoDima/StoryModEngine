package com.dimalab.storymodengine.client.vfx.gpu

import com.dimalab.storymodengine.client.gpu.ComputeProgram
import com.dimalab.storymodengine.client.gpu.GpuStats
import com.dimalab.storymodengine.client.gpu.SmeGpuCaps
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.mojang.blaze3d.systems.RenderSystem
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL20
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale

object GpuVfx {

    private val systems: MutableSet<GpuParticleSystem> = Collections.newSetFromMap(IdentityHashMap())
    var spawned = 0L
    var drawn = 0
    private var drawnLastFrame = 0

    fun register(system: GpuParticleSystem) {
        systems += system
        GpuStats.choose("VFX", "COMPUTE", "${systems.size} GPU-эмиттеров")
    }

    fun unregister(system: GpuParticleSystem) {
        systems -= system
    }

    fun frame() {
        drawnLastFrame = drawn
        drawn = 0
    }

    fun active(): Int = systems.size

    fun alive(): Int = systems.sumOf { it.aliveEstimate }

    fun depthWanted(): Boolean = systems.any { it.layout.usesDepth }

    fun enabledNow(): Boolean = SmeGpuCaps.computeAvailable() &&
        com.dimalab.storymodengine.client.gpu.GpuConfig.vfx() == com.dimalab.storymodengine.client.gpu.GpuConfig.Vfx.AUTO

    fun lines(): List<String> {
        if (!SmeGpuCaps.computeSupported()) return listOf("GPU-частицы: недоступны — ${SmeGpuCaps.computeUnavailableReason()}")
        val out = ArrayList<String>()
        out += String.format(Locale.ROOT, "GPU-частицы: %d эмиттеров · ~%d живых · %d отрисовок за кадр · спавнов всего %d · программ %d",
            systems.size, alive(), drawnLastFrame, spawned, ComputeProgram.generation())
        if (depthWanted()) out += "  столкновения по глубине: " + if (GpuDepthFrame.valid) "есть снимок глубины" else "нет снимка (шейдерпак или копия недоступна)"
        return out
    }
}

object GpuDepthFrame {

    var valid = false
        private set
    private var texture = 0
    private val viewProjection = Matrix4f()
    private val inverse = Matrix4f()
    private var camX = 0.0
    private var camY = 0.0
    private var camZ = 0.0
    private var texelX = 0f
    private var texelY = 0f
    private val matrix = FloatArray(16)

    fun capture(pose: Matrix4f, cameraX: Double, cameraY: Double, cameraZ: Double) {
        if (!VfxSceneDepth.capture()) {
            valid = false
            return
        }
        texture = VfxSceneDepth.texture()
        viewProjection.set(RenderSystem.getProjectionMatrix()).mul(pose)
        inverse.set(viewProjection).invert()
        camX = cameraX
        camY = cameraY
        camZ = cameraZ
        val size = VfxSceneDepth.screenSize()
        texelX = 1f / size[0]
        texelY = 1f / size[1]
        valid = texture != 0
    }

    fun bind(program: ComputeProgram, emitter: EmitterInstance, unit: Int) {
        GL20.glUniform1i(program.uniform("uDepthValid"), if (valid) 1 else 0)
        if (!valid) return
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit)
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture)
        GL20.glUniform1i(program.uniform("uDepth"), unit)
        viewProjection.get(matrix)
        GL20.glUniformMatrix4fv(program.uniform("uDepthViewProj"), false, matrix)
        inverse.get(matrix)
        GL20.glUniformMatrix4fv(program.uniform("uDepthInvViewProj"), false, matrix)
        val effect = emitter.effect
        val local = emitter.def.space == SimulationSpace.LOCAL
        val ox = effect.originX + (if (local) effect.offsetX() else 0f) - camX
        val oy = effect.originY + (if (local) effect.offsetY() else 0f) - camY
        val oz = effect.originZ + (if (local) effect.offsetZ() else 0f) - camZ
        GL20.glUniform3f(program.uniform("uDepthOrigin"), ox.toFloat(), oy.toFloat(), oz.toFloat())
        GL20.glUniform2f(program.uniform("uDepthTexel"), texelX, texelY)
        GL20.glUniform1f(program.uniform("uDepthThickness"), 0.6f)
    }
}

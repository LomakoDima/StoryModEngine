package com.dimalab.storymodengine.client.vfx.gpu

import com.dimalab.storymodengine.client.gpu.GlStateGuard
import com.dimalab.storymodengine.client.gpu.GpuBuffer
import com.dimalab.storymodengine.client.gpu.GpuDispatch
import com.dimalab.storymodengine.client.gpu.SmeGpuCaps
import com.dimalab.storymodengine.client.vfx.definition.SimulationSpace
import com.dimalab.storymodengine.client.vfx.render.VfxShadowPass
import com.dimalab.storymodengine.client.vfx.render.VfxView
import com.dimalab.storymodengine.client.vfx.sim.EmitterInstance
import com.dimalab.storymodengine.client.vfx.sim.ParticleBuffer
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.core.BlockPos
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL15
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL30
import org.lwjgl.opengl.GL32
import org.lwjgl.opengl.GL40
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

class GpuParticleSystem(val emitter: EmitterInstance, val layout: GpuEmitterLayout) {

    val capacity: Int = run {
        val bySsbo = (SmeGpuCaps.maxStorageBlock() / PARTICLE_BYTES).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        emitter.def.max.coerceIn(1, min(MAX_CAPACITY, max(bySsbo, 1)))
    }
    val stagingCapacity: Int = capacity.coerceAtMost(STAGING_LIMIT)
    private val quadsPerParticle = if (layout.renderer.def.frameBlend) 2 else 1
    private val quadsMax = capacity * quadsPerParticle

    private val stateA = GpuBuffer.staticCopy(capacity.toLong() * PARTICLE_BYTES)
    private val stateB = GpuBuffer.staticCopy(capacity.toLong() * PARTICLE_BYTES)
    private val counters = GpuBuffer.dynamic(16)
    private val spawn = GpuBuffer.dynamic(stagingCapacity.toLong() * PARTICLE_BYTES)
    private val params = GpuBuffer.dynamic(layout.paramCount.toLong() * 4)
    private val vertices = GpuBuffer.staticCopy(quadsMax.toLong() * 4 * VERTEX_BYTES)
    private val command = GpuBuffer.dynamic(32)
    private val readback = GpuBuffer.dynamic(16)
    private var vao = 0

    private val paramValues = FloatArray(layout.paramCount)
    private val paramBytes: ByteBuffer = MemoryUtil.memAlloc(layout.paramCount * 4)
    private val spawnBytes: ByteBuffer = MemoryUtil.memAlloc(stagingCapacity * PARTICLE_BYTES)
    private val zero: ByteBuffer = MemoryUtil.memCalloc(4)
    private val commandReset: ByteBuffer = MemoryUtil.memAlloc(20).also {
        it.putInt(0, 0); it.putInt(4, 1); it.putInt(8, 0); it.putInt(12, 0); it.putInt(16, 0)
    }
    private val countRead: ByteBuffer = MemoryUtil.memAlloc(8)

    private var inIndex = 0
    private var flipped = false
    private var released = false
    private var stepsSinceRead = 0
    private var readFence = 0L
    private var readIndex = 0

    var aliveEstimate = 0
        private set
    var exactAlive = -1
        private set
    private var lastSpawnTime = Float.NEGATIVE_INFINITY
    private var maxLife = 0f
    private var drawnFrame = -1L

    init {
        counters.upload(0, intArrayOf(0, 0, 0, 0))
        command.upload(0, commandReset)
        GpuVfx.register(this)
    }

    private fun stateIn(): GpuBuffer = if (flipped) stateB else stateA

    private fun stateOut(): GpuBuffer = if (flipped) stateA else stateB

    fun step(dt: Float, staging: ParticleBuffer) {
        if (released) return
        val programs = layout.programs()
        val outIndex = 1 - inIndex
        layout.writeParams(emitter, dt, paramValues)
        paramBytes.clear()
        paramBytes.asFloatBuffer().put(paramValues)
        params.upload(0, paramBytes)
        zero.clear()
        counters.upload(outIndex * 4L, zero)
        val spawned = staging.count.coerceAtMost(stagingCapacity)
        if (spawned > 0) packSpawn(staging, spawned)
        GlStateGuard.saveWith2d(8, IntArray(0), if (layout.usesDepth) intArrayOf(DEPTH_UNIT) else IntArray(0)).use {
            GpuDispatch.begin("VFX update")
            stateIn().bindStorage(0)
            stateOut().bindStorage(1)
            counters.bindStorage(2)
            spawn.bindStorage(3)
            params.bindStorage(4)
            val update = programs[0]
            update.use()
            GL20.glUniform1f(update.uniform("uDt"), dt)
            GL30.glUniform1ui(update.uniform("uIn"), inIndex)
            GL30.glUniform1ui(update.uniform("uOut"), outIndex)
            GL30.glUniform1ui(update.uniform("uCapacity"), capacity)
            if (layout.usesDepth) GpuDepthFrame.bind(update, emitter, DEPTH_UNIT)
            GpuDispatch.dispatchGroups(update.groupsFor(capacity), 1, 1)
            if (spawned > 0) {
                GpuDispatch.storageBarrier()
                val append = programs[1]
                append.use()
                GL30.glUniform1ui(append.uniform("uOut"), outIndex)
                GL30.glUniform1ui(append.uniform("uCapacity"), capacity)
                GL30.glUniform1ui(append.uniform("uSpawnCount"), spawned)
                GpuDispatch.dispatchGroups(append.groupsFor(spawned), 1, 1)
            }
            GpuDispatch.storageBarrier()
            GpuDispatch.end("VFX update")
        }
        if (spawned > 0) {
            lastSpawnTime = emitter.time
            aliveEstimate = (aliveEstimate + spawned).coerceAtMost(capacity)
            GpuVfx.spawned += spawned
        }
        staging.clear()
        inIndex = outIndex
        flipped = !flipped
        if (emitter.time - lastSpawnTime > maxLife + dt) aliveEstimate = 0
        pollCount()
    }

    fun spawnRoom(staging: ParticleBuffer): Int = (stagingCapacity - staging.count).coerceAtLeast(0)

    private fun packSpawn(staging: ParticleBuffer, n: Int) {
        spawnBytes.clear()
        for (i in 0 until n) {
            spawnBytes.putFloat(staging.x[i]).putFloat(staging.y[i]).putFloat(staging.z[i]).putFloat(staging.age[i])
            spawnBytes.putFloat(staging.px[i]).putFloat(staging.py[i]).putFloat(staging.pz[i]).putFloat(staging.life[i])
            spawnBytes.putFloat(staging.vx[i]).putFloat(staging.vy[i]).putFloat(staging.vz[i]).putFloat(staging.seed[i])
            spawnBytes.putFloat(staging.r[i]).putFloat(staging.g[i]).putFloat(staging.b[i]).putFloat(staging.a[i])
            spawnBytes.putFloat(staging.rot[i]).putFloat(staging.prot[i]).putFloat(staging.spin[i]).putFloat(staging.size[i])
            spawnBytes.putInt(staging.flags[i]).putInt(0).putInt(0).putInt(0)
            if (staging.life[i] > maxLife) maxLife = staging.life[i]
        }
        spawnBytes.flip()
        spawn.upload(0, spawnBytes)
    }

    private fun pollCount() {
        if (readFence != 0L) {
            val status = GL32.glClientWaitSync(readFence, 0, 0L)
            if (status == GL32.GL_ALREADY_SIGNALED || status == GL32.GL_CONDITION_SATISFIED) {
                GL32.glDeleteSync(readFence)
                readFence = 0L
                countRead.clear()
                readback.read(0, countRead)
                exactAlive = min(countRead.getInt(readIndex * 4), capacity)
                aliveEstimate = exactAlive
            }
            return
        }
        stepsSinceRead++
        if (stepsSinceRead >= READ_EVERY) {
            stepsSinceRead = 0
            readIndex = inIndex
            GL15.glBindBuffer(org.lwjgl.opengl.GL31.GL_COPY_READ_BUFFER, counters.id())
            GL15.glBindBuffer(org.lwjgl.opengl.GL31.GL_COPY_WRITE_BUFFER, readback.id())
            org.lwjgl.opengl.GL31.glCopyBufferSubData(org.lwjgl.opengl.GL31.GL_COPY_READ_BUFFER, org.lwjgl.opengl.GL31.GL_COPY_WRITE_BUFFER, 0L, 0L, 8L)
            GL15.glBindBuffer(org.lwjgl.opengl.GL31.GL_COPY_READ_BUFFER, 0)
            GL15.glBindBuffer(org.lwjgl.opengl.GL31.GL_COPY_WRITE_BUFFER, 0)
            readFence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
        }
    }

    fun prepareDraw(view: VfxView): Boolean {
        if (released || aliveEstimate <= 0) return false
        val frame = com.dimalab.storymodengine.client.model.RenderFrameClock.currentFrame()
        if (drawnFrame == frame) return true
        drawnFrame = frame
        val renderer = layout.renderer
        val def = renderer.def
        val sprite = renderer.gpuSprite()
        val effect = emitter.effect
        val partial = view.partial
        var baseX = (effect.originX - view.camX).toFloat()
        var baseY = (effect.originY - view.camY).toFloat()
        var baseZ = (effect.originZ - view.camZ).toFloat()
        if (emitter.def.space == SimulationSpace.LOCAL) {
            baseX += (effect.prevPosX + (effect.posX - effect.prevPosX) * partial - effect.originX).toFloat()
            baseY += (effect.prevPosY + (effect.posY - effect.prevPosY) * partial - effect.originY).toFloat()
            baseZ += (effect.prevPosZ + (effect.posZ - effect.prevPosZ) * partial - effect.originZ).toFloat()
        }
        val frames = def.frames.coerceAtLeast(1)
        val blending = def.frameBlend && frames > 1 && !VfxShadowPass.active && effect.distance <= def.frameBlendDistance
        val level = view.level
        val light = if (def.emissive || level == null) {
            LightTexture.FULL_BRIGHT
        } else {
            LevelRenderer.getLightColor(level, BlockPos.containing(effect.originX + effect.offsetX(), effect.originY + effect.offsetY(), effect.originZ + effect.offsetZ()))
        }
        val expand = layout.programs()[2]
        commandReset.clear()
        command.upload(0, commandReset)
        GlStateGuard.save(8).use {
            GpuDispatch.begin("VFX expand")
            stateIn().bindStorage(0)
            counters.bindStorage(2)
            params.bindStorage(4)
            vertices.bindStorage(5)
            command.bindStorage(6)
            expand.use()
            GL30.glUniform1ui(expand.uniform("uIn"), inIndex)
            GL30.glUniform1ui(expand.uniform("uCapacity"), capacity)
            GL20.glUniform3f(expand.uniform("uBase"), baseX, baseY, baseZ)
            GL20.glUniform3f(expand.uniform("uRight"), view.rightX, view.rightY, view.rightZ)
            GL20.glUniform3f(expand.uniform("uUp"), view.upX, view.upY, view.upZ)
            GL20.glUniform1f(expand.uniform("uPartial"), partial)
            GL20.glUniform1f(expand.uniform("uStep"), view.step)
            GL20.glUniform4f(expand.uniform("uSprite"), sprite.u0, sprite.v0, sprite.u1, sprite.v1)
            GL20.glUniform4f(expand.uniform("uFlip"), def.columns.toFloat(), def.rows.toFloat(), frames.toFloat(), def.fps)
            GL20.glUniform1i(expand.uniform("uRandomStart"), if (def.randomStart) 1 else 0)
            GL20.glUniform1i(expand.uniform("uAlign"), def.align.ordinal)
            GL20.glUniform1f(expand.uniform("uStretch"), def.stretch)
            GL20.glUniform1f(expand.uniform("uLength"), def.length)
            GL20.glUniform1i(expand.uniform("uFrameBlend"), if (blending) 1 else 0)
            GL30.glUniform1ui(expand.uniform("uLight"), light)
            GL30.glUniform1ui(expand.uniform("uQuadsMax"), quadsMax)
            GL20.glUniform1f(expand.uniform("uAlphaScale"), if (VfxShadowPass.active) VfxShadowPass.density else 1f)
            GpuDispatch.dispatchGroups(expand.groupsFor(capacity), 1, 1)
            GpuDispatch.drawBarrier()
            GpuDispatch.end("VFX expand")
        }
        return true
    }

    fun draw(shader: ShaderInstance) {
        if (released) return
        if (vao == 0) {
            vao = GL30.glGenVertexArrays()
            GL30.glBindVertexArray(vao)
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertices.id())
            DefaultVertexFormat.PARTICLE.setupBufferState()
        }
        val indexBuffer = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS)
        for (i in 0 until 12) shader.setSampler("Sampler$i", RenderSystem.getShaderTexture(i))
        shader.MODEL_VIEW_MATRIX?.set(RenderSystem.getModelViewMatrix())
        shader.PROJECTION_MATRIX?.set(RenderSystem.getProjectionMatrix())
        shader.INVERSE_VIEW_ROTATION_MATRIX?.set(RenderSystem.getInverseViewRotationMatrix())
        shader.COLOR_MODULATOR?.set(RenderSystem.getShaderColor())
        shader.FOG_START?.set(RenderSystem.getShaderFogStart())
        shader.FOG_END?.set(RenderSystem.getShaderFogEnd())
        shader.FOG_COLOR?.set(RenderSystem.getShaderFogColor())
        shader.FOG_SHAPE?.set(RenderSystem.getShaderFogShape().index)
        shader.TEXTURE_MATRIX?.set(RenderSystem.getTextureMatrix())
        shader.GAME_TIME?.set(RenderSystem.getShaderGameTime())
        shader.SCREEN_SIZE?.let {
            val window = Minecraft.getInstance().window
            it.set(window.width.toFloat(), window.height.toFloat())
        }
        RenderSystem.setupShaderLights(shader)
        shader.apply()
        GL30.glBindVertexArray(vao)
        indexBuffer.bind(quadsMax * 6)
        val previousIndirect = GL11.glGetInteger(GL40.GL_DRAW_INDIRECT_BUFFER_BINDING)
        GL15.glBindBuffer(GL40.GL_DRAW_INDIRECT_BUFFER, command.id())
        GL40.glDrawElementsIndirect(GL11.GL_TRIANGLES, indexBuffer.type().asGLType, 0L)
        GL15.glBindBuffer(GL40.GL_DRAW_INDIRECT_BUFFER, previousIndirect)
        shader.clear()
        GL30.glBindVertexArray(0)
        BufferUploader.invalidate()
        GpuVfx.drawn++
    }

    fun release() {
        if (released) return
        released = true
        if (readFence != 0L) GL32.glDeleteSync(readFence)
        readFence = 0L
        stateA.delete(); stateB.delete(); counters.delete(); spawn.delete(); params.delete(); vertices.delete(); command.delete(); readback.delete()
        if (vao != 0) GL30.glDeleteVertexArrays(vao)
        vao = 0
        MemoryUtil.memFree(paramBytes)
        MemoryUtil.memFree(spawnBytes)
        MemoryUtil.memFree(zero)
        MemoryUtil.memFree(commandReset)
        MemoryUtil.memFree(countRead)
        GpuVfx.unregister(this)
    }

    companion object {
        const val PARTICLE_BYTES = 96
        const val VERTEX_BYTES = 28
        const val MAX_CAPACITY = 1_000_000
        const val STAGING_LIMIT = 65_536
        const val READ_EVERY = 20
        const val DEPTH_UNIT = 7
    }
}

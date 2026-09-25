package com.dimalab.storymodengine.client.editor.viewport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSelection
import com.dimalab.storymodengine.client.model.IrisCompat
import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.mixin.client.LevelRendererAccessor
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.Marker
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30

enum class CameraPreviewSize(val title: String, val fraction: Float) { SMALL("S", 0.24f), MEDIUM("M", 0.33f), LARGE("L", 0.46f) }

object CameraPreview {

    private const val MIN_INTERVAL_NANOS = 33_000_000L

    var enabled by mutableStateOf(true)
    var size by mutableStateOf(CameraPreviewSize.MEDIUM)
    var pinnedId by mutableStateOf<Int?>(null)
    var thirds by mutableStateOf(false)
    var blockedByShaders by mutableStateOf(false)
        private set

    @JvmStatic
    var rendering = false
        private set

    private var target: TextureTarget? = null
    private var marker: Marker? = null
    private var fov = 70.0
    private var lastRenderNanos = 0L
    private var failed = false
    var frameReady = false
        private set

    fun camera(): SmeActorEntity? {
        if (!EditorViewport.isOpen || !enabled) return null
        val level = Minecraft.getInstance().level ?: return null
        pinnedId?.let { id ->
            val pinned = level.getEntity(id) as? SmeActorEntity
            if (pinned != null && pinned.isAlive && pinned.kind() == ActorKind.CAMERA) return pinned
            pinnedId = null
        }
        val primary = EditorSelection.entityId?.let { level.getEntity(it) } as? SmeActorEntity ?: return null
        return primary.takeIf { it.isAlive && it.kind() == ActorKind.CAMERA }
    }

    fun fovOf(actor: SmeActorEntity): Double = actor.props().getDouble("fov").takeIf { it > 1.0 } ?: 70.0

    fun textureId(): Int = target?.colorTextureId ?: -1

    fun aspect(): Float = target?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: (16f / 9f)

    @JvmStatic
    fun fovOverride(): Double? = if (rendering) fov else null

    @JvmStatic
    fun onRenderTickStart(partialTick: Float) {
        val actor = camera()
        if (actor == null) {
            frameReady = false
            return
        }
        blockedByShaders = IrisCompat.isShaderPackActive()
        if (blockedByShaders || failed) return
        val now = System.nanoTime()
        if (frameReady && now - lastRenderNanos < MIN_INTERVAL_NANOS) return
        lastRenderNanos = now
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return
        if (minecraft.player == null) return
        val main = minecraft.mainRenderTarget
        val copy = ensureTarget(main)
        val camera = marker?.takeIf { it.level() === level } ?: Marker(EntityType.MARKER, level).also { marker = it }
        camera.setPos(actor.x, actor.y, actor.z)
        camera.yRot = actor.yRot
        camera.xRot = actor.xRot
        camera.setOldPosAndRot()
        fov = fovOf(actor)

        val previousCamera = minecraft.cameraEntity
        val previousCull = minecraft.smartCull
        val previousHit = minecraft.hitResult
        val previousPick = minecraft.crosshairPickEntity
        val frustum = (minecraft.levelRenderer as LevelRendererAccessor).`sme$needsFrustumUpdate`()
        rendering = true
        try {
            minecraft.setCameraEntity(camera)
            minecraft.gameRenderer.setRenderHand(false)
            minecraft.smartCull = false
            frustum.set(true)
            main.bindWrite(true)
            minecraft.gameRenderer.renderLevel(partialTick, Util.getNanos(), PoseStack())
            blit(main, copy)
            frameReady = true
        } catch (e: Exception) {
            failed = true
            EngineLog.channel("Editor").error("Предпросмотр камеры отключён: {}", e.toString())
        } finally {
            rendering = false
            minecraft.setCameraEntity(previousCamera ?: minecraft.player)
            minecraft.gameRenderer.setRenderHand(true)
            minecraft.smartCull = previousCull
            minecraft.hitResult = previousHit
            minecraft.crosshairPickEntity = previousPick
            frustum.set(true)
            main.bindWrite(true)
        }
    }

    private fun ensureTarget(main: RenderTarget): TextureTarget {
        val existing = target
        if (existing != null && existing.width == main.width && existing.height == main.height) return existing
        existing?.destroyBuffers()
        val created = TextureTarget(main.width, main.height, false, Minecraft.ON_OSX)
        created.setFilterMode(GL11.GL_LINEAR)
        target = created
        frameReady = false
        return created
    }

    private fun blit(from: RenderTarget, to: RenderTarget) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId)
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId)
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST)
        to.bindWrite(false)
        RenderSystem.colorMask(false, false, false, true)
        RenderSystem.clearColor(0f, 0f, 0f, 1f)
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX)
        RenderSystem.colorMask(true, true, true, true)
    }

    fun lookThrough() {
        val actor = camera() ?: return
        EditorCamera.lookFrom(actor.position(), actor.yRot, actor.xRot)
    }

    fun toggle() {
        enabled = !enabled
        failed = false
    }

    fun release() {
        target?.destroyBuffers()
        target = null
        marker = null
        frameReady = false
    }
}

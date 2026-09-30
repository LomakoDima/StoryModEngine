package com.dimalab.storymodengine.client.vfx.preview

import com.dimalab.storymodengine.client.postfx.PostFxCapabilities
import com.dimalab.storymodengine.client.postfx.PostFxRequest
import com.dimalab.storymodengine.client.postfx.PostFxStack
import com.dimalab.storymodengine.client.vfx.screen.VfxScreenEffects
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.GameRenderer
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30

object VfxPostFxPreview {

    private const val BACKGROUND = 0x15181D

    private var target: TextureTarget? = null
    private val pending = ArrayList<PostFxRequest>()

    fun render(scene: VfxPreviewScene, camera: com.dimalab.storymodengine.client.editor.assetedit.viewport3d.OrbitCamera, width: Int, height: Int) {
        pending.clear()
        if (PostFxCapabilities.enabled && scene.instances.isNotEmpty()) {
            val aspect = width / height.toFloat().coerceAtLeast(1f)
            val frame = VfxPreviewRenderer.projectorFrame(camera, aspect)
            VfxScreenEffects.collectFrom(
                scene.instances,
                frame.eye.x.toDouble(),
                frame.eye.y.toDouble(),
                frame.eye.z.toDouble(),
            ) { pending += it }
        }
        val fbo = if (pending.isEmpty()) null else ensure(width, height)
        if (fbo == null) {
            VfxPreviewRenderer.render(scene, camera, width, height)
            return
        }
        val previous = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
        fbo.clear(Minecraft.ON_OSX)
        fbo.bindWrite(true)
        VfxPreviewRenderer.render(scene, camera, width, height)
        PostFxStack.runIsolated(fbo, scene.partial, pending)
        fbo.unbindWrite()
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous)
        RenderSystem.viewport(0, 0, width, height)
        blit(fbo.colorTextureId)
    }

    fun release() {
        target?.let {
            com.dimalab.storymodengine.client.postfx.PostFxChain.releaseFor(it)
            it.destroyBuffers()
        }
        target = null
    }

    private fun ensure(width: Int, height: Int): TextureTarget? {
        if (width <= 0 || height <= 0) return null
        val existing = target
        if (existing != null && existing.width == width && existing.height == height) return existing
        if (existing != null) {
            com.dimalab.storymodengine.client.postfx.PostFxChain.releaseFor(existing)
            existing.destroyBuffers()
        }
        val created = try {
            TextureTarget(width, height, true, Minecraft.ON_OSX)
        } catch (e: Exception) {
            target = null
            return null
        }
        created.setClearColor(
            (BACKGROUND shr 16 and 0xFF) / 255f,
            (BACKGROUND shr 8 and 0xFF) / 255f,
            (BACKGROUND and 0xFF) / 255f,
            1f,
        )
        created.setFilterMode(GL11.GL_LINEAR)
        target = created
        return created
    }

    private fun blit(textureId: Int) {
        RenderSystem.disableDepthTest()
        RenderSystem.disableBlend()
        RenderSystem.setShaderTexture(0, textureId)
        RenderSystem.setShader(GameRenderer::getPositionTexShader)
        RenderSystem.setProjectionMatrix(Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z)
        val modelView = RenderSystem.getModelViewStack()
        modelView.pushPose()
        modelView.setIdentity()
        RenderSystem.applyModelViewMatrix()
        val builder = Tesselator.getInstance().builder
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)
        builder.vertex(-1.0, -1.0, 0.0).uv(0f, 0f).endVertex()
        builder.vertex(1.0, -1.0, 0.0).uv(1f, 0f).endVertex()
        builder.vertex(1.0, 1.0, 0.0).uv(1f, 1f).endVertex()
        builder.vertex(-1.0, 1.0, 0.0).uv(0f, 1f).endVertex()
        BufferUploader.drawWithShader(builder.end())
        modelView.popPose()
        RenderSystem.applyModelViewMatrix()
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
    }
}

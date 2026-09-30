package com.dimalab.storymodengine.client.postfx

import com.dimalab.storymodengine.mixin.client.BlendModeAccessor
import com.mojang.blaze3d.shaders.BlendMode
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.renderer.ShaderInstance
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL14

class GlStateGuard {

    private val textures = IntArray(3)
    private var shader: ShaderInstance? = null
    private var blendMode: BlendMode? = null
    private var blend = false
    private val blendFunc = IntArray(4)
    private var blendEquation = GL14.GL_FUNC_ADD

    fun save() {
        for (slot in textures.indices) textures[slot] = RenderSystem.getShaderTexture(slot)
        shader = RenderSystem.getShader()
        blendMode = BlendModeAccessor.`sme$getLastApplied`()
        blend = GL11.glIsEnabled(GL11.GL_BLEND)
        blendFunc[0] = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB)
        blendFunc[1] = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB)
        blendFunc[2] = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA)
        blendFunc[3] = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)
        blendEquation = GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_BLEND_EQUATION_RGB)
    }

    fun restore() {
        if (blend) RenderSystem.enableBlend() else RenderSystem.disableBlend()
        RenderSystem.blendFuncSeparate(blendFunc[0], blendFunc[1], blendFunc[2], blendFunc[3])
        RenderSystem.blendEquation(blendEquation)
        BlendModeAccessor.`sme$setLastApplied`(blendMode)
        for (slot in textures.indices) RenderSystem.setShaderTexture(slot, textures[slot])
        val previous = shader
        if (previous != null) RenderSystem.setShader { previous }
        shader = null
        blendMode = null
    }
}

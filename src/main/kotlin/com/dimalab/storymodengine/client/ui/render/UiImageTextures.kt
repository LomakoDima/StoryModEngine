package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import org.lwjgl.opengl.GL11

object UiImageTextures {

    class Resolved(val location: ResourceLocation, val textureId: Int, val width: Int, val height: Int)

    fun resolve(source: String): Resolved? {
        if (source.isEmpty()) {
            return null
        }
        val location = ResourceLocation.tryParse(if (source.contains(':')) source else "minecraft:$source") ?: return null
        val textureId = Minecraft.getInstance().textureManager.getTexture(location).id
        GlStateManager._bindTexture(textureId)
        val width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH)
        val height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT)
        if (width <= 0 || height <= 0) {
            return null
        }
        return Resolved(location, textureId, width, height)
    }
}

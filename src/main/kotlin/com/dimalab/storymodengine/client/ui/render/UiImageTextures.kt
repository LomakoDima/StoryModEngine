package com.dimalab.storymodengine.client.ui.render

import com.mojang.blaze3d.platform.GlStateManager
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import org.lwjgl.opengl.GL11

/**
 * Resolves an `Image` source to a texture the UI can draw, and reports its real pixel size.
 *
 * Loading goes through vanilla's `TextureManager`, which loads a texture on first use, keeps it, and
 * substitutes its missing-texture checkerboard for a path that does not exist — so a typo shows up on
 * screen instead of silently drawing nothing. The size is read back from GL on every call rather than
 * cached: a resource reload can re-upload a texture into the same id at a different size, and asking
 * for a texture's dimensions is a metadata query, not a pixel read.
 */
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

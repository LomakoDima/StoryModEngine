package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.common.cinematic.format.SmeCutscene
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.ResourceLocation

object CutsceneThumbnails {

    const val WIDTH = 320
    const val HEIGHT = 180

    private val textures = HashMap<String, Pair<Int, DynamicTexture>>()
    private val files = HashMap<ResourceLocation, ByteArray?>()

    fun invalidate(file: ResourceLocation) {
        files.remove(file)
    }

    fun invalidateAll() {
        files.clear()
    }

    fun forFile(file: ResourceLocation): ByteArray? {
        val open = CutsceneEditing.document
        if (open != null && open.entry.id == file) return open.thumbnail(SmeCutscene.MAIN)
        return files.getOrPut(file) {
            val container = CutsceneCatalog.projectContainer(file) ?: CutsceneCatalog.loadedContainer(file)
            container?.let { it.thumbnails[SmeCutscene.MAIN] ?: it.thumbnails.values.firstOrNull() }
        }
    }

    private val broken = HashMap<String, Int>()

    fun textureId(key: String, png: ByteArray): Int {
        val hash = png.contentHashCode()
        val existing = textures[key]
        if (existing != null && existing.first == hash) return existing.second.id
        if (broken[key] == hash) return 0
        existing?.second?.close()
        textures.remove(key)
        val buffer = org.lwjgl.system.MemoryUtil.memAlloc(png.size)
        return try {
            buffer.put(png)
            buffer.rewind()
            val texture = DynamicTexture(NativeImage.read(buffer))
            textures[key] = hash to texture
            broken.remove(key)
            texture.id
        } catch (e: Exception) {
            broken[key] = hash
            EngineLog.channel("Editor").warn("Preview {} unreadable: {}", key, e.toString())
            0
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(buffer)
        }
    }

    fun capture(): ByteArray? {
        val minecraft = Minecraft.getInstance()
        val rect = EditorViewport.rect
        if (rect.width <= 0f || rect.height <= 0f) return null
        val scale = minecraft.window.guiScale
        return try {
            Screenshot.takeScreenshot(minecraft.mainRenderTarget).use { full ->
                val left = (UiScale.toGui(rect.x) * scale).toInt().coerceIn(0, full.width - 1)
                val top = (UiScale.toGui(rect.y) * scale).toInt().coerceIn(0, full.height - 1)
                val right = (UiScale.toGui(rect.x + rect.width) * scale).toInt().coerceIn(left + 1, full.width)
                val bottom = (UiScale.toGui(rect.y + rect.height) * scale).toInt().coerceIn(top + 1, full.height)
                var width = right - left
                var height = bottom - top
                if (width * HEIGHT > height * WIDTH) width = height * WIDTH / HEIGHT else height = width * HEIGHT / WIDTH
                val x = left + (right - left - width) / 2
                val y = top + (bottom - top - height) / 2
                NativeImage(WIDTH, HEIGHT, false).use { out ->
                    full.resizeSubRectTo(x, y, width, height, out)
                    out.asByteArray()
                }
            }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not capture cutscene preview: {}", e.toString())
            null
        }
    }
}

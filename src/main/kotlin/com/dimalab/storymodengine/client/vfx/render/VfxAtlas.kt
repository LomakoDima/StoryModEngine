package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import kotlin.math.sqrt

class VfxSprite(val page: Int, val u0: Float, val v0: Float, val u1: Float, val v1: Float)

class VfxAtlasPage(val location: ResourceLocation, val linear: Boolean, val width: Int, val height: Int)

data class TextureRequest(val texture: ResourceLocation, val linear: Boolean)

object VfxAtlas {

    private const val PAGE_SIZE = 1024
    private const val PADDING = 2
    val MISSING: ResourceLocation = ResourceLocation(StoryModEngine.MODID, "vfx/builtin_soft")

    var pages: List<VfxAtlasPage> = emptyList()
        private set
    private var sprites: Map<TextureRequest, VfxSprite> = emptyMap()
    private var textures: List<DynamicTexture> = emptyList()

    fun sprite(request: TextureRequest): VfxSprite =
        sprites[request] ?: sprites[TextureRequest(MISSING, request.linear)] ?: VfxSprite(0, 0f, 0f, 1f, 1f)

    fun textureFile(texture: ResourceLocation): ResourceLocation =
        if (texture.path.endsWith(".png")) texture else ResourceLocation(texture.namespace, "textures/${texture.path}.png")

    fun rebuild(requests: Collection<TextureRequest>, manager: ResourceManager) {
        release()
        val wanted = LinkedHashSet(requests)
        wanted += TextureRequest(MISSING, true)
        wanted += TextureRequest(MISSING, false)
        val built = HashMap<TextureRequest, VfxSprite>()
        val newPages = ArrayList<VfxAtlasPage>()
        val newTextures = ArrayList<DynamicTexture>()
        for (linear in listOf(true, false)) {
            val images = ArrayList<Pair<TextureRequest, NativeImage>>()
            for (request in wanted.filter { it.linear == linear }) {
                val image = if (request.texture == MISSING) softCircle(64) else load(request.texture, manager)
                if (image == null) continue
                if (image.width > PAGE_SIZE - PADDING * 2 || image.height > PAGE_SIZE - PADDING * 2) {
                    EngineLog.channel("Vfx").warn("Texture {} is larger than {} px — skipped", request.texture, PAGE_SIZE)
                    image.close()
                    continue
                }
                images += request to image
            }
            images.sortByDescending { it.second.height }
            var page: NativeImage? = null
            var cursorX = 0
            var cursorY = 0
            var rowHeight = 0
            fun flush() {
                val current = page ?: return
                val index = newPages.size
                val location = ResourceLocation(StoryModEngine.MODID, "vfx_atlas/${if (linear) "linear" else "nearest"}_$index")
                val texture = DynamicTexture(current)
                texture.setFilter(linear, false)
                Minecraft.getInstance().textureManager.register(location, texture)
                newPages += VfxAtlasPage(location, linear, current.width, current.height)
                newTextures += texture
                page = null
            }
            for ((request, image) in images) {
                val w = image.width + PADDING * 2
                val h = image.height + PADDING * 2
                if (page != null && cursorX + w > PAGE_SIZE) {
                    cursorX = 0
                    cursorY += rowHeight
                    rowHeight = 0
                }
                if (page != null && cursorY + h > PAGE_SIZE) flush()
                if (page == null) {
                    page = NativeImage(PAGE_SIZE, PAGE_SIZE, true).also { it.fillRect(0, 0, PAGE_SIZE, PAGE_SIZE, 0) }
                    cursorX = 0
                    cursorY = 0
                    rowHeight = 0
                }
                val target = page!!
                val x = cursorX + PADDING
                val y = cursorY + PADDING
                image.copyRect(target, 0, 0, x, y, image.width, image.height, false, false)
                image.close()
                val inset = if (linear) 0.5f else 0.01f
                val index = newPages.size
                built[request] = VfxSprite(
                    index,
                    (x + inset) / PAGE_SIZE, (y + inset) / PAGE_SIZE,
                    (x + image.width - inset) / PAGE_SIZE, (y + image.height - inset) / PAGE_SIZE,
                )
                cursorX += w
                rowHeight = maxOf(rowHeight, h)
            }
            flush()
        }
        pages = newPages
        textures = newTextures
        sprites = built
    }

    private fun load(texture: ResourceLocation, manager: ResourceManager): NativeImage? {
        val file = textureFile(texture)
        val resource = manager.getResource(file).orElse(null)
        if (resource == null) {
            EngineLog.channel("Vfx").warn("VFX texture {} not found — using the soft fallback", file)
            return null
        }
        return try {
            resource.open().use { NativeImage.read(it) }
        } catch (e: Exception) {
            EngineLog.channel("Vfx").warn("VFX texture {} could not be read: {}", file, e.toString())
            null
        }
    }

    private fun softCircle(size: Int): NativeImage {
        val image = NativeImage(size, size, true)
        val half = size / 2f
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dx = (x + 0.5f - half) / half
                val dy = (y + 0.5f - half) / half
                val d = sqrt(dx * dx + dy * dy)
                val a = ((1f - d).coerceIn(0f, 1f)).let { it * it }
                val alpha = (a * 255f).toInt()
                image.setPixelRGBA(x, y, (alpha shl 24) or 0xFFFFFF)
            }
        }
        return image
    }

    fun release() {
        val manager = Minecraft.getInstance().textureManager
        for (page in pages) manager.release(page.location)
        textures = emptyList()
        pages = emptyList()
        sprites = emptyMap()
    }
}

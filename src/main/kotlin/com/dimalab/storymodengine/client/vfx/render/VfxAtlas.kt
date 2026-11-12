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

class VfxAtlasPage(val location: ResourceLocation, val linear: Boolean, val width: Int, val height: Int, val premultiplied: ResourceLocation = location)

data class TextureRequest(val texture: ResourceLocation, val linear: Boolean)

object VfxAtlas {

    private const val MIN_PAGE_SIZE = 1024
    private const val PADDING = 2

    private fun maxTextureSize(): Int = try {
        com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize().coerceAtLeast(MIN_PAGE_SIZE)
    } catch (e: Throwable) {
        MIN_PAGE_SIZE
    }

    private fun pageSizeFor(largest: Int, limit: Int): Int {
        var size = MIN_PAGE_SIZE
        val needed = largest + PADDING * 2
        while (size < needed && size < limit) size = size shl 1
        return size.coerceAtMost(limit)
    }
    val MISSING: ResourceLocation = ResourceLocation(StoryModEngine.MODID, "vfx/builtin_soft")

    var pages: List<VfxAtlasPage> = emptyList()
        private set
    var generation = 0
        private set
    private var sprites: Map<TextureRequest, VfxSprite> = emptyMap()
    private var textures: List<DynamicTexture> = emptyList()

    private val EMPTY = VfxSprite(0, 0f, 0f, 0f, 0f)

    fun has(request: TextureRequest): Boolean = sprites.containsKey(request)

    fun sprite(request: TextureRequest): VfxSprite =
        sprites[request] ?: sprites[TextureRequest(MISSING, request.linear)] ?: EMPTY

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
        val limit = maxTextureSize()
        for (linear in listOf(true, false)) {
            val images = ArrayList<Pair<TextureRequest, NativeImage>>()
            for (request in wanted.filter { it.linear == linear }) {
                val image = if (request.texture == MISSING) softCircle(64) else load(request.texture, manager)
                if (image == null) continue
                if (image.width > limit - PADDING * 2 || image.height > limit - PADDING * 2) {
                    EngineLog.channel("Vfx").warn("Texture {} is larger than {} px — skipped", request.texture, limit)
                    image.close()
                    continue
                }
                images += request to image
            }
            images.sortByDescending { it.second.height }
            val largest = images.maxOfOrNull { maxOf(it.second.width, it.second.height) } ?: 0
            val pageSize = pageSizeFor(largest, limit)
            var page: NativeImage? = null
            var cursorX = 0
            var cursorY = 0
            var rowHeight = 0
            fun flush() {
                val current = page ?: return
                val index = newPages.size
                val location = ResourceLocation(StoryModEngine.MODID, "vfx_atlas/${if (linear) "linear" else "nearest"}_$index")
                val premultipliedLocation = ResourceLocation(StoryModEngine.MODID, "vfx_atlas/${if (linear) "linear" else "nearest"}_${index}_pm")
                val premultiplied = DynamicTexture(premultiply(current))
                premultiplied.setFilter(linear, false)
                Minecraft.getInstance().textureManager.register(premultipliedLocation, premultiplied)
                val texture = DynamicTexture(current)
                texture.setFilter(linear, false)
                Minecraft.getInstance().textureManager.register(location, texture)
                newPages += VfxAtlasPage(location, linear, current.width, current.height, premultipliedLocation)
                newTextures += texture
                newTextures += premultiplied
                page = null
            }
            for ((request, image) in images) {
                val w = image.width + PADDING * 2
                val h = image.height + PADDING * 2
                if (page != null && cursorX + w > pageSize) {
                    cursorX = 0
                    cursorY += rowHeight
                    rowHeight = 0
                }
                if (page != null && cursorY + h > pageSize) flush()
                if (page == null) {
                    page = NativeImage(pageSize, pageSize, true).also { it.fillRect(0, 0, pageSize, pageSize, 0) }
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
                    (x + inset) / pageSize, (y + inset) / pageSize,
                    (x + image.width - inset) / pageSize, (y + image.height - inset) / pageSize,
                )
                cursorX += w
                rowHeight = maxOf(rowHeight, h)
            }
            flush()
        }
        pages = newPages
        textures = newTextures
        sprites = built
        generation++
    }

    private fun load(texture: ResourceLocation, manager: ResourceManager): NativeImage? {
        val embedded = com.dimalab.storymodengine.client.vfx.format.VfxEmbeddedTextures.get(texture)
        if (embedded != null) {
            return try {
                java.io.ByteArrayInputStream(embedded).use { NativeImage.read(it) }
            } catch (e: Exception) {
                EngineLog.channel("Vfx").warn("Embedded VFX texture {} is broken: {}", texture, e.toString())
                null
            }
        }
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

    const val PREMULTIPLIED_FLOOR = 34

    fun premultiplyPixel(abgr: Int): Int {
        val a = abgr ushr 24
        if (a < 2) return 0
        val floor = maxOf(a, PREMULTIPLIED_FLOOR)
        val c0 = ((abgr and 0xFF) * a + floor / 2) / floor
        val c1 = (((abgr ushr 8) and 0xFF) * a + floor / 2) / floor
        val c2 = (((abgr ushr 16) and 0xFF) * a + floor / 2) / floor
        return (floor shl 24) or (c2.coerceAtMost(255) shl 16) or (c1.coerceAtMost(255) shl 8) or c0.coerceAtMost(255)
    }

    private fun premultiply(source: NativeImage): NativeImage {
        val image = NativeImage(source.width, source.height, true)
        for (y in 0 until source.height) {
            for (x in 0 until source.width) {
                image.setPixelRGBA(x, y, premultiplyPixel(source.getPixelRGBA(x, y)))
            }
        }
        return image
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
        for (page in pages) {
            manager.release(page.location)
            if (page.premultiplied != page.location) manager.release(page.premultiplied)
        }
        textures = emptyList()
        pages = emptyList()
        sprites = emptyMap()
    }
}

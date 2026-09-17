package com.dimalab.storymodengine.client.ui.text.font

import com.dimalab.storymodengine.client.ui.text.msdf.MsdfBitmap
import com.dimalab.storymodengine.client.ui.text.msdf.MsdfGenerator
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.platform.NativeImage
import org.lwjgl.opengl.GL11
import org.lwjgl.system.MemoryUtil
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

internal class UiGlyphAtlas(
    val name: String,
    private val file: StbFontFile,
    val pixelsPerEm: Double = PIXELS_PER_EM,
    val rangePx: Double = RANGE_PX,
) : AutoCloseable {

    class Glyph(
        val textureId: Int,
        val u0: Float, val v0: Float, val u1: Float, val v1: Float,
        val left: Float, val top: Float, val right: Float, val bottom: Float,
    )

    private class Baked(val codePoint: Int, val bitmap: MsdfBitmap?)

    private class Page(val textureId: Int, val pixels: ByteArray) {
        var shelfX = GUTTER
        var shelfY = GUTTER
        var shelfHeight = 0
    }

    private val ready = ConcurrentHashMap<Int, Glyph>()
    private val requested = ConcurrentHashMap.newKeySet<Int>()
    private val baked = ConcurrentLinkedQueue<Baked>()
    private val pages = ArrayList<Page>()

    @Volatile
    private var closed = false

    fun glyph(codePoint: Int): Glyph? {
        val found = ready[codePoint]
        if (found != null) {
            return found.takeUnless { it === EMPTY }
        }
        request(codePoint, urgent = true)
        return null
    }

    fun prebake(codePoints: IntArray) {
        for (codePoint in codePoints) request(codePoint, urgent = false)
    }

    private fun request(codePoint: Int, urgent: Boolean) {
        if (closed || !requested.add(codePoint)) {
            return
        }
        BAKERS.execute(BakeTask(urgent) {
            if (closed) return@BakeTask
            val bitmap = try {
                file.outline(codePoint)?.let { shape ->
                    MsdfGenerator.colorEdges(shape)
                    MsdfGenerator.generate(shape, pixelsPerEm, rangePx)
                }
            } catch (e: Exception) {
                EngineLog.channel("Ui").warn("Could not bake glyph U+{} of font '{}': {}", Integer.toHexString(codePoint), name, e.toString())
                null
            }
            baked.add(Baked(codePoint, bitmap))
        })
    }

    fun pump(budget: Int): Int {
        var done = 0
        while (done < budget && !closed) {
            val next = baked.poll() ?: break
            val bitmap = next.bitmap
            ready[next.codePoint] = if (bitmap == null) EMPTY else place(bitmap)
            done++
        }
        return done
    }

    private fun place(bitmap: MsdfBitmap): Glyph {
        if (bitmap.width + GUTTER * 2 > PAGE_SIZE || bitmap.height + GUTTER * 2 > PAGE_SIZE) {
            return EMPTY
        }
        var page = pages.lastOrNull()
        if (page != null && page.shelfX + bitmap.width + GUTTER > PAGE_SIZE) {
            page.shelfY += page.shelfHeight + GUTTER
            page.shelfX = GUTTER
            page.shelfHeight = 0
        }
        if (page == null || page.shelfY + bitmap.height + GUTTER > PAGE_SIZE) {
            page = createPage()
        }
        val x = page.shelfX
        val y = page.shelfY
        page.shelfX += bitmap.width + GUTTER
        page.shelfHeight = maxOf(page.shelfHeight, bitmap.height)

        for (row in 0 until bitmap.height) {
            System.arraycopy(bitmap.rgb, row * bitmap.width * 3, page.pixels, ((y + row) * PAGE_SIZE + x) * 3, bitmap.width * 3)
        }
        upload(page.textureId, x, y, bitmap.width, bitmap.height, bitmap.rgb)

        val size = PAGE_SIZE.toFloat()
        val emPerPixel = (1.0 / bitmap.pixelsPerEm).toFloat()
        return Glyph(
            page.textureId,
            x / size, y / size, (x + bitmap.width) / size, (y + bitmap.height) / size,
            bitmap.originX.toFloat(), bitmap.originY.toFloat(),
            bitmap.originX.toFloat() + bitmap.width * emPerPixel, bitmap.originY.toFloat() - bitmap.height * emPerPixel,
        )
    }

    private fun createPage(): Page {
        val id = GlStateManager._genTexture()
        GlStateManager._bindTexture(id)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8, PAGE_SIZE, PAGE_SIZE, 0, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, null)
        return Page(id, ByteArray(PAGE_SIZE * PAGE_SIZE * 3)).also { pages += it }
    }

    private fun upload(textureId: Int, x: Int, y: Int, width: Int, height: Int, rgb: ByteArray) {
        val buffer = MemoryUtil.memAlloc(rgb.size)
        try {
            buffer.put(rgb).flip()
            GlStateManager._bindTexture(textureId)
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0)
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0)
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0)
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1)
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x, y, width, height, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, buffer)
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4)
        } finally {
            MemoryUtil.memFree(buffer)
        }
    }

    fun dump(directory: Path): List<Path> {
        Files.createDirectories(directory)
        val safeName = name.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
        return pages.mapIndexed { index, page ->
            val path = directory.resolve("${safeName}_$index.png")
            NativeImage(NativeImage.Format.RGBA, PAGE_SIZE, PAGE_SIZE, false).use { image ->
                for (y in 0 until PAGE_SIZE) {
                    for (x in 0 until PAGE_SIZE) {
                        val base = (y * PAGE_SIZE + x) * 3
                        val r = page.pixels[base].toInt() and 0xFF
                        val g = page.pixels[base + 1].toInt() and 0xFF
                        val b = page.pixels[base + 2].toInt() and 0xFF
                        image.setPixelRGBA(x, y, (0xFF shl 24) or (b shl 16) or (g shl 8) or r)
                    }
                }
                image.writeToFile(path)
            }
            path
        }
    }

    override fun close() {
        closed = true
        for (page in pages) GlStateManager._deleteTexture(page.textureId)
        pages.clear()
        ready.clear()
        baked.clear()
    }

    private class BakeTask(urgent: Boolean, private val action: () -> Unit) : Runnable, Comparable<BakeTask> {
        private val order = (if (urgent) 0L else 1L shl 62) + SEQUENCE.getAndIncrement()
        override fun run() = action()
        override fun compareTo(other: BakeTask): Int = order.compareTo(other.order)
    }

    companion object {
        const val PAGE_SIZE = 1024
        const val PIXELS_PER_EM = 48.0
        const val RANGE_PX = 16.0
        private const val GUTTER = 2
        private const val GL_CLAMP_TO_EDGE = 0x812F

        private val EMPTY = Glyph(0, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        private val SEQUENCE = AtomicLong()

        private val BAKERS = ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS, PriorityBlockingQueue<Runnable>(),
        ) { runnable -> Thread(runnable, "SME MSDF glyph baker").apply { isDaemon = true } }
    }
}

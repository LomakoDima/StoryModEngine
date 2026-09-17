package com.dimalab.storymodengine.client.ui.text.font

import com.dimalab.storymodengine.client.ui.text.msdf.CubicSegment
import com.dimalab.storymodengine.client.ui.text.msdf.LinearSegment
import com.dimalab.storymodengine.client.ui.text.msdf.MsdfContour
import com.dimalab.storymodengine.client.ui.text.msdf.MsdfShape
import com.dimalab.storymodengine.client.ui.text.msdf.QuadraticSegment
import org.lwjgl.stb.STBTTFontinfo
import org.lwjgl.stb.STBTruetype
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

internal class StbFontFile private constructor(private val data: ByteBuffer, private val info: STBTTFontinfo) : AutoCloseable {

    private val emScale: Float = STBTruetype.stbtt_ScaleForMappingEmToPixels(info, 1f)

    val ascent: Float
    val descent: Float
    val lineGap: Float

    private var closed = false

    init {
        MemoryStack.stackPush().use { stack ->
            val ascentBuffer = stack.mallocInt(1)
            val descentBuffer = stack.mallocInt(1)
            val gapBuffer = stack.mallocInt(1)
            STBTruetype.stbtt_GetFontVMetrics(info, ascentBuffer, descentBuffer, gapBuffer)
            ascent = ascentBuffer.get(0) * emScale
            descent = descentBuffer.get(0) * emScale
            lineGap = gapBuffer.get(0) * emScale
        }
    }

    @Synchronized
    fun glyphIndex(codePoint: Int): Int = if (closed) 0 else STBTruetype.stbtt_FindGlyphIndex(info, codePoint)

    @Synchronized
    fun advance(codePoint: Int): Float {
        if (closed) return 0f
        MemoryStack.stackPush().use { stack ->
            val advance = stack.mallocInt(1)
            val bearing = stack.mallocInt(1)
            STBTruetype.stbtt_GetGlyphHMetrics(info, STBTruetype.stbtt_FindGlyphIndex(info, codePoint), advance, bearing)
            return advance.get(0) * emScale
        }
    }

    @Synchronized
    fun kerning(left: Int, right: Int): Float {
        if (closed) return 0f
        val a = STBTruetype.stbtt_FindGlyphIndex(info, left)
        val b = STBTruetype.stbtt_FindGlyphIndex(info, right)
        if (a == 0 || b == 0) return 0f
        return STBTruetype.stbtt_GetGlyphKernAdvance(info, a, b) * emScale
    }

    @Synchronized
    fun outline(codePoint: Int): MsdfShape? {
        if (closed) return null
        val glyph = STBTruetype.stbtt_FindGlyphIndex(info, codePoint)
        val vertices = STBTruetype.stbtt_GetGlyphShape(info, glyph) ?: return null
        try {
            val shape = MsdfShape()
            var contour: MsdfContour? = null
            var penX = 0.0
            var penY = 0.0
            for (i in 0 until vertices.remaining()) {
                val vertex = vertices.get(i)
                val x = vertex.x() * emScale.toDouble()
                val y = vertex.y() * emScale.toDouble()
                when (vertex.type()) {
                    STBTruetype.STBTT_vmove -> {
                        contour = MsdfContour().also { shape.contours += it }
                    }
                    STBTruetype.STBTT_vline -> contour?.edges?.let { edges ->
                        if (x != penX || y != penY) edges += LinearSegment(penX, penY, x, y)
                    }
                    STBTruetype.STBTT_vcurve -> contour?.edges?.add(
                        QuadraticSegment(penX, penY, vertex.cx() * emScale.toDouble(), vertex.cy() * emScale.toDouble(), x, y),
                    )
                    STBTruetype.STBTT_vcubic -> contour?.edges?.add(
                        CubicSegment(
                            penX, penY,
                            vertex.cx() * emScale.toDouble(), vertex.cy() * emScale.toDouble(),
                            vertex.cx1() * emScale.toDouble(), vertex.cy1() * emScale.toDouble(),
                            x, y,
                        ),
                    )
                }
                penX = x
                penY = y
            }
            shape.contours.removeAll { it.edges.isEmpty() }
            return shape.takeUnless { it.isEmpty }
        } finally {
            STBTruetype.stbtt_FreeShape(info, vertices)
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        info.free()
        MemoryUtil.memFree(data)
    }

    companion object {
        fun open(bytes: ByteArray): StbFontFile? {
            val data = MemoryUtil.memAlloc(bytes.size)
            data.put(bytes).flip()
            val info = STBTTFontinfo.malloc()
            val offset = STBTruetype.stbtt_GetFontOffsetForIndex(data, 0)
            if (offset < 0 || !STBTruetype.stbtt_InitFont(info, data, offset)) {
                info.free()
                MemoryUtil.memFree(data)
                return null
            }
            return StbFontFile(data, info)
        }
    }
}

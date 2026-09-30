package com.dimalab.storymodengine.client.vfx.format

import com.dimalab.storymodengine.common.format.SmeContainer
import com.dimalab.storymodengine.common.format.SmeContainerException
import com.dimalab.storymodengine.common.format.SmeSection
import com.google.gson.JsonObject
import java.io.InputStream

class SmeVfxFile(val root: JsonObject, val textures: Map<String, ByteArray>)

class SmeVfxException(message: String) : RuntimeException(message)

object SmeVfx {

    const val EXTENSION = "smevfx"
    const val VERSION = 1

    private val MAGIC = "SMEVFX".toByteArray(Charsets.US_ASCII)

    private const val SECTION_STRINGS = 1
    private const val SECTION_TREE = 2
    private const val SECTION_TEXTURE = 3

    fun isContainer(bytes: ByteArray): Boolean = SmeContainer.isContainer(bytes, MAGIC)

    fun encode(root: JsonObject, textures: Map<String, ByteArray> = emptyMap()): ByteArray {
        val trees = SmeContainer.encodeTrees(listOf(root))
        val sections = ArrayList<SmeSection>()
        sections += SmeSection(SECTION_STRINGS, trees.strings)
        sections += SmeSection(SECTION_TREE, trees.trees[0])
        for ((name, png) in textures) sections += SmeSection(SECTION_TEXTURE, SmeContainer.namedBlob(name, png))
        return SmeContainer.write(MAGIC, VERSION, sections)
    }

    fun decode(input: InputStream): SmeVfxFile = decode(input.readBytes())

    fun decode(bytes: ByteArray): SmeVfxFile {
        try {
            val data = SmeContainer.read(bytes, MAGIC, VERSION, EXTENSION)
            val strings = SmeContainer.readStrings(data.first(SECTION_STRINGS))
            val tree = data.first(SECTION_TREE) ?: throw SmeVfxException("the container has no tree section")
            val root = SmeContainer.decodeTree(tree, strings) as? JsonObject
                ?: throw SmeVfxException("the tree section is not an object")
            val textures = LinkedHashMap<String, ByteArray>()
            for (payload in data.all(SECTION_TEXTURE)) {
                val (name, png) = SmeContainer.readNamedBlob(payload)
                textures[name] = png
            }
            return SmeVfxFile(root, textures)
        } catch (e: SmeContainerException) {
            throw SmeVfxException(e.message ?: "malformed .smevfx container")
        }
    }
}

package com.dimalab.storymodengine.client.vfx.format

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import kotlin.math.floor

class SmeVfxFile(val root: JsonObject, val textures: Map<String, ByteArray>)

class SmeVfxException(message: String) : RuntimeException(message)

object SmeVfx {

    const val EXTENSION = "smevfx"
    const val VERSION = 1

    private val MAGIC = "SMEVFX".toByteArray(Charsets.US_ASCII)

    private const val SECTION_STRINGS = 1
    private const val SECTION_TREE = 2
    private const val SECTION_TEXTURE = 3

    private const val VALUE_NULL = 0
    private const val VALUE_FALSE = 1
    private const val VALUE_TRUE = 2
    private const val VALUE_INT = 3
    private const val VALUE_FLOAT = 4
    private const val VALUE_DOUBLE = 5
    private const val VALUE_STRING = 6
    private const val VALUE_ARRAY = 7
    private const val VALUE_OBJECT = 8

    fun isContainer(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC.size) return false
        for (index in MAGIC.indices) {
            if (bytes[index] != MAGIC[index]) return false
        }
        return true
    }

    fun encode(root: JsonObject, textures: Map<String, ByteArray> = emptyMap()): ByteArray {
        val strings = LinkedHashMap<String, Int>()
        val tree = ByteArrayOutputStream()
        DataOutputStream(tree).use { writeValue(it, root, strings) }
        val names = ByteArrayOutputStream()
        DataOutputStream(names).use { stream ->
            writeVarInt(stream, strings.size)
            for (text in strings.keys) {
                val raw = text.toByteArray(Charsets.UTF_8)
                writeVarInt(stream, raw.size)
                stream.write(raw)
            }
        }
        val out = ByteArrayOutputStream()
        val stream = DataOutputStream(out)
        stream.write(MAGIC)
        stream.writeByte(VERSION)
        stream.writeShort(2 + textures.size)
        writeSection(stream, SECTION_STRINGS, names.toByteArray())
        writeSection(stream, SECTION_TREE, tree.toByteArray())
        for ((name, png) in textures) {
            val body = ByteArrayOutputStream()
            DataOutputStream(body).use { entry ->
                val raw = name.toByteArray(Charsets.UTF_8)
                writeVarInt(entry, raw.size)
                entry.write(raw)
                entry.write(png)
            }
            writeSection(stream, SECTION_TEXTURE, body.toByteArray())
        }
        stream.flush()
        return out.toByteArray()
    }

    fun decode(input: InputStream): SmeVfxFile = decode(input.readBytes())

    fun decode(bytes: ByteArray): SmeVfxFile {
        if (!isContainer(bytes)) throw SmeVfxException("not a .smevfx container")
        val stream = DataInputStream(ByteArrayInputStream(bytes))
        stream.skipBytes(MAGIC.size)
        val version = stream.readUnsignedByte()
        if (version > VERSION) throw SmeVfxException("format version $version is newer than $VERSION")
        val sections = stream.readUnsignedShort()
        var strings: List<String> = emptyList()
        var root: JsonObject? = null
        val textures = LinkedHashMap<String, ByteArray>()
        for (index in 0 until sections) {
            val tag = stream.readUnsignedByte()
            val length = stream.readInt()
            if (length < 0) throw SmeVfxException("section $tag has a negative length")
            val payload = ByteArray(length)
            stream.readFully(payload)
            when (tag) {
                SECTION_STRINGS -> strings = readStrings(payload)
                SECTION_TREE -> {
                    val value = DataInputStream(ByteArrayInputStream(payload)).use { readValue(it, strings) }
                    root = value as? JsonObject ?: throw SmeVfxException("the tree section is not an object")
                }
                SECTION_TEXTURE -> {
                    val entry = DataInputStream(ByteArrayInputStream(payload))
                    val nameLength = readVarInt(entry)
                    val raw = ByteArray(nameLength)
                    entry.readFully(raw)
                    textures[String(raw, Charsets.UTF_8)] = entry.readBytes()
                }
                else -> Unit
            }
        }
        return SmeVfxFile(root ?: throw SmeVfxException("the container has no tree section"), textures)
    }

    private fun writeSection(stream: DataOutputStream, tag: Int, payload: ByteArray) {
        stream.writeByte(tag)
        stream.writeInt(payload.size)
        stream.write(payload)
    }

    private fun readStrings(payload: ByteArray): List<String> {
        val stream = DataInputStream(ByteArrayInputStream(payload))
        val count = readVarInt(stream)
        val result = ArrayList<String>(count)
        for (index in 0 until count) {
            val raw = ByteArray(readVarInt(stream))
            stream.readFully(raw)
            result += String(raw, Charsets.UTF_8)
        }
        return result
    }

    private fun writeValue(stream: DataOutputStream, element: JsonElement, strings: LinkedHashMap<String, Int>) {
        when {
            element.isJsonNull -> stream.writeByte(VALUE_NULL)
            element.isJsonObject -> {
                val entries = element.asJsonObject.entrySet()
                stream.writeByte(VALUE_OBJECT)
                writeVarInt(stream, entries.size)
                for ((key, value) in entries) {
                    writeVarInt(stream, intern(key, strings))
                    writeValue(stream, value, strings)
                }
            }
            element.isJsonArray -> {
                val array = element.asJsonArray
                stream.writeByte(VALUE_ARRAY)
                writeVarInt(stream, array.size())
                for (value in array) writeValue(stream, value, strings)
            }
            else -> writePrimitive(stream, element.asJsonPrimitive, strings)
        }
    }

    private fun writePrimitive(stream: DataOutputStream, primitive: JsonPrimitive, strings: LinkedHashMap<String, Int>) {
        if (primitive.isBoolean) {
            stream.writeByte(if (primitive.asBoolean) VALUE_TRUE else VALUE_FALSE)
            return
        }
        if (primitive.isString) {
            stream.writeByte(VALUE_STRING)
            writeVarInt(stream, intern(primitive.asString, strings))
            return
        }
        val value = primitive.asDouble
        if (value == floor(value) && !value.isInfinite() && kotlin.math.abs(value) < 9.0e15) {
            stream.writeByte(VALUE_INT)
            writeVarLong(stream, value.toLong())
            return
        }
        if (value.toFloat().toDouble() == value) {
            stream.writeByte(VALUE_FLOAT)
            stream.writeFloat(value.toFloat())
            return
        }
        stream.writeByte(VALUE_DOUBLE)
        stream.writeDouble(value)
    }

    private fun readValue(stream: DataInputStream, strings: List<String>): JsonElement = when (val tag = stream.readUnsignedByte()) {
        VALUE_NULL -> JsonNull.INSTANCE
        VALUE_FALSE -> JsonPrimitive(false)
        VALUE_TRUE -> JsonPrimitive(true)
        VALUE_INT -> JsonPrimitive(readVarLong(stream))
        VALUE_FLOAT -> JsonPrimitive(stream.readFloat())
        VALUE_DOUBLE -> JsonPrimitive(stream.readDouble())
        VALUE_STRING -> JsonPrimitive(string(strings, readVarInt(stream)))
        VALUE_ARRAY -> {
            val size = readVarInt(stream)
            val array = JsonArray()
            for (index in 0 until size) array.add(readValue(stream, strings))
            array
        }
        VALUE_OBJECT -> {
            val size = readVarInt(stream)
            val json = JsonObject()
            for (index in 0 until size) {
                val key = string(strings, readVarInt(stream))
                json.add(key, readValue(stream, strings))
            }
            json
        }
        else -> throw SmeVfxException("unknown value tag $tag")
    }

    private fun string(strings: List<String>, index: Int): String =
        strings.getOrNull(index) ?: throw SmeVfxException("string $index is out of the table")

    private fun intern(text: String, strings: LinkedHashMap<String, Int>): Int =
        strings.getOrPut(text) { strings.size }

    private fun writeVarInt(stream: DataOutputStream, value: Int) = writeVarLong(stream, value.toLong())

    private fun writeVarLong(stream: DataOutputStream, value: Long) {
        var zigzag = (value shl 1) xor (value shr 63)
        while (true) {
            val part = (zigzag and 0x7F).toInt()
            zigzag = zigzag ushr 7
            if (zigzag == 0L) {
                stream.writeByte(part)
                return
            }
            stream.writeByte(part or 0x80)
        }
    }

    private fun readVarInt(stream: DataInputStream): Int = readVarLong(stream).toInt()

    private fun readVarLong(stream: DataInputStream): Long {
        var shift = 0
        var result = 0L
        while (shift < 64) {
            val part = stream.readUnsignedByte()
            result = result or ((part and 0x7F).toLong() shl shift)
            if (part and 0x80 == 0) {
                return (result ushr 1) xor -(result and 1L)
            }
            shift += 7
        }
        throw SmeVfxException("malformed varint")
    }
}

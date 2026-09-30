package com.dimalab.storymodengine.common.format

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.floor

class SmeContainerException(message: String) : RuntimeException(message)

class SmeSection(@JvmField val tag: Int, @JvmField val payload: ByteArray)

class SmeContainerData(@JvmField val version: Int, @JvmField val sections: List<SmeSection>) {
    fun first(tag: Int): ByteArray? = sections.firstOrNull { it.tag == tag }?.payload

    fun all(tag: Int): List<ByteArray> = sections.filter { it.tag == tag }.map { it.payload }
}

class SmeTrees(@JvmField val strings: ByteArray, @JvmField val trees: List<ByteArray>)

object SmeContainer {

    private const val VALUE_NULL = 0
    private const val VALUE_FALSE = 1
    private const val VALUE_TRUE = 2
    private const val VALUE_INT = 3
    private const val VALUE_FLOAT = 4
    private const val VALUE_DOUBLE = 5
    private const val VALUE_STRING = 6
    private const val VALUE_ARRAY = 7
    private const val VALUE_OBJECT = 8

    @JvmStatic
    fun isContainer(bytes: ByteArray, magic: ByteArray): Boolean {
        if (bytes.size < magic.size) return false
        for (index in magic.indices) {
            if (bytes[index] != magic[index]) return false
        }
        return true
    }

    @JvmStatic
    fun write(magic: ByteArray, version: Int, sections: List<SmeSection>): ByteArray {
        val out = ByteArrayOutputStream()
        val stream = DataOutputStream(out)
        stream.write(magic)
        stream.writeByte(version)
        stream.writeShort(sections.size)
        for (section in sections) {
            stream.writeByte(section.tag)
            stream.writeInt(section.payload.size)
            stream.write(section.payload)
        }
        stream.flush()
        return out.toByteArray()
    }

    @JvmStatic
    fun read(bytes: ByteArray, magic: ByteArray, maxVersion: Int, kind: String): SmeContainerData {
        if (!isContainer(bytes, magic)) throw SmeContainerException("not a .$kind container")
        val stream = DataInputStream(ByteArrayInputStream(bytes))
        stream.skipBytes(magic.size)
        val version = stream.readUnsignedByte()
        if (version > maxVersion) throw SmeContainerException("format version $version is newer than $maxVersion")
        val count = stream.readUnsignedShort()
        val sections = ArrayList<SmeSection>(count)
        for (index in 0 until count) {
            val tag = stream.readUnsignedByte()
            val length = stream.readInt()
            if (length < 0) throw SmeContainerException("section $tag has a negative length")
            val payload = ByteArray(length)
            stream.readFully(payload)
            sections += SmeSection(tag, payload)
        }
        return SmeContainerData(version, sections)
    }

    @JvmStatic
    fun encodeTrees(roots: List<JsonElement>): SmeTrees {
        val strings = LinkedHashMap<String, Int>()
        val trees = roots.map { root ->
            val tree = ByteArrayOutputStream()
            DataOutputStream(tree).use { writeValue(it, root, strings) }
            tree.toByteArray()
        }
        val names = ByteArrayOutputStream()
        DataOutputStream(names).use { stream ->
            writeVarInt(stream, strings.size)
            for (text in strings.keys) {
                val raw = text.toByteArray(Charsets.UTF_8)
                writeVarInt(stream, raw.size)
                stream.write(raw)
            }
        }
        return SmeTrees(names.toByteArray(), trees)
    }

    @JvmStatic
    fun readStrings(payload: ByteArray?): List<String> {
        if (payload == null) return emptyList()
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

    @JvmStatic
    fun decodeTree(payload: ByteArray, strings: List<String>): JsonElement =
        DataInputStream(ByteArrayInputStream(payload)).use { readValue(it, strings) }

    @JvmStatic
    fun namedBlob(name: String, bytes: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).use { entry ->
            val raw = name.toByteArray(Charsets.UTF_8)
            writeVarInt(entry, raw.size)
            entry.write(raw)
            entry.write(bytes)
        }
        return body.toByteArray()
    }

    @JvmStatic
    fun readNamedBlob(payload: ByteArray): Pair<String, ByteArray> {
        val entry = DataInputStream(ByteArrayInputStream(payload))
        val raw = ByteArray(readVarInt(entry))
        entry.readFully(raw)
        return String(raw, Charsets.UTF_8) to entry.readBytes()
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
        else -> throw SmeContainerException("unknown value tag $tag")
    }

    private fun string(strings: List<String>, index: Int): String =
        strings.getOrNull(index) ?: throw SmeContainerException("string $index is out of the table")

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
        throw SmeContainerException("malformed varint")
    }
}

package com.dimalab.storymodengine.common.replay.format

import com.dimalab.storymodengine.common.format.SmeContainer
import com.dimalab.storymodengine.common.format.SmeContainerException
import com.dimalab.storymodengine.common.format.SmeSection
import com.dimalab.storymodengine.common.replay.TakeActor
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeBlocks
import com.dimalab.storymodengine.common.replay.TakeBreaks
import com.dimalab.storymodengine.common.replay.TakeChannel
import com.dimalab.storymodengine.common.replay.TakeEnvironment
import com.dimalab.storymodengine.common.replay.TakeEvents
import com.dimalab.storymodengine.common.replay.TakeHeader
import com.dimalab.storymodengine.common.replay.TakeLevelEvent
import com.dimalab.storymodengine.common.replay.TakeModel
import com.dimalab.storymodengine.common.replay.TakeParticle
import com.dimalab.storymodengine.common.replay.TakeProfile
import com.dimalab.storymodengine.common.replay.TakeSound
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

class SmeReplayException(message: String) : RuntimeException(message)

class TakeSummaryActor(
    @JvmField val id: Int,
    @JvmField val label: String,
    @JvmField val type: String,
    @JvmField val player: Boolean,
    @JvmField val spawnTick: Int,
    @JvmField val endTick: Int,
)

class TakeSummary(
    @JvmField val header: TakeHeader,
    @JvmField val actors: List<TakeSummaryActor>,
    @JvmField val thumbnail: ByteArray?,
)

object SmeReplay {

    const val EXTENSION = "smereplay"
    const val VERSION = 1
    const val FOLDER = "replays"

    private val MAGIC = "SMEREP".toByteArray(Charsets.US_ASCII)

    private const val SECTION_STRINGS = 1
    private const val SECTION_HEADER = 2
    private const val SECTION_BODY = 3
    private const val SECTION_THUMBNAIL = 4

    @JvmStatic
    fun isContainer(bytes: ByteArray): Boolean = SmeContainer.isContainer(bytes, MAGIC)

    @JvmStatic
    fun isReplayPath(path: String): Boolean = path.endsWith(".$EXTENSION")

    @JvmStatic
    fun encode(take: TakeModel): ByteArray {
        val trees = SmeContainer.encodeTrees(listOf(headerJson(take)))
        val sections = ArrayList<SmeSection>()
        sections += SmeSection(SECTION_STRINGS, trees.strings)
        sections += SmeSection(SECTION_HEADER, trees.trees[0])
        sections += SmeSection(SECTION_BODY, body(take))
        take.thumbnail?.let { sections += SmeSection(SECTION_THUMBNAIL, it) }
        return SmeContainer.write(MAGIC, VERSION, sections)
    }

    @JvmStatic
    fun summary(bytes: ByteArray): TakeSummary {
        val (root, data) = readHeader(bytes)
        val header = header(root)
        val actors = root.getAsJsonArray("actors")?.map { element ->
            val o = element.asJsonObject
            val type = o.get("type")?.asString ?: "?"
            val label = o.get("name")?.takeIf { !it.isJsonNull }?.asString
                ?: o.getAsJsonObject("profile")?.get("name")?.asString
                ?: type.substringAfter(':')
            TakeSummaryActor(
                o.get("id")?.asInt ?: 0, label, type, o.get("kind")?.asString == "player",
                o.get("spawn")?.asInt ?: 0, o.get("end")?.asInt ?: 0,
            )
        } ?: emptyList()
        return TakeSummary(header, actors, data.first(SECTION_THUMBNAIL))
    }

    @JvmStatic
    fun decode(bytes: ByteArray): TakeModel {
        val (root, data) = readHeader(bytes)
        val header = header(root)
        val metas = root.getAsJsonArray("actors") ?: JsonArray()
        val body = data.first(SECTION_BODY) ?: throw SmeReplayException("the container has no body section")
        try {
            DataInputStream(java.io.BufferedInputStream(InflaterInputStream(ByteArrayInputStream(body), java.util.zip.Inflater(), 1 shl 16), 1 shl 16)).use { input ->
                return readBody(input, header, metas, data.first(SECTION_THUMBNAIL))
            }
        } catch (e: SmeReplayException) {
            throw e
        } catch (e: Exception) {
            throw SmeReplayException("damaged body: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun readHeader(bytes: ByteArray): Pair<JsonObject, com.dimalab.storymodengine.common.format.SmeContainerData> {
        try {
            val data = SmeContainer.read(bytes, MAGIC, VERSION, EXTENSION)
            val strings = SmeContainer.readStrings(data.first(SECTION_STRINGS))
            val tree = data.first(SECTION_HEADER) ?: throw SmeReplayException("the container has no header section")
            val root = SmeContainer.decodeTree(tree, strings) as? JsonObject
                ?: throw SmeReplayException("the header section is not an object")
            return root to data
        } catch (e: SmeReplayException) {
            throw e
        } catch (e: Exception) {
            throw SmeReplayException(e.message ?: "malformed .$EXTENSION container (${e.javaClass.simpleName})")
        }
    }

    private fun headerJson(take: TakeModel): JsonObject {
        val h = take.header
        val root = JsonObject()
        root.addProperty("format", "sme:replay")
        root.addProperty("version", VERSION)
        root.addProperty("name", h.name)
        root.addProperty("dimension", h.dimension)
        val origin = JsonObject()
        origin.addProperty("x", h.originX)
        origin.addProperty("y", h.originY)
        origin.addProperty("z", h.originZ)
        origin.addProperty("yaw", h.originYaw)
        root.add("origin", origin)
        root.addProperty("radius", h.radius)
        root.addProperty("duration", h.durationTicks)
        root.addProperty("recordedAt", h.recordedAt)
        root.addProperty("recorder", h.recorder)
        val mods = JsonArray()
        h.mods.forEach { mods.add(it) }
        root.add("mods", mods)
        val actors = JsonArray()
        for (actor in take.actors) {
            val o = JsonObject()
            o.addProperty("id", actor.id)
            o.addProperty("type", actor.type)
            o.addProperty("kind", actor.kind.name.lowercase())
            actor.name?.let { o.addProperty("name", it) }
            actor.profile?.let { profile ->
                val p = JsonObject()
                p.addProperty("id", profile.id)
                p.addProperty("name", profile.name)
                profile.textures?.let { p.addProperty("textures", it) }
                profile.signature?.let { p.addProperty("signature", it) }
                o.add("profile", p)
            }
            o.addProperty("nbt", actor.nbt)
            o.addProperty("spawn", actor.spawnTick)
            o.addProperty("end", actor.endTick)
            if (actor.died) o.addProperty("died", true)
            actors.add(o)
        }
        root.add("actors", actors)
        val counts = JsonObject()
        counts.addProperty("blocks", take.blocks.size)
        counts.addProperty("sounds", take.sounds.size)
        counts.addProperty("particles", take.particles.size)
        counts.addProperty("levelEvents", take.levelEvents.size)
        root.add("counts", counts)
        return root
    }

    private fun header(root: JsonObject): TakeHeader {
        val version = root.get("version")?.asInt ?: 0
        if (version > VERSION) throw SmeReplayException("the take was written by a newer version ($version > $VERSION)")
        val origin = root.getAsJsonObject("origin") ?: JsonObject()
        return TakeHeader(
            root.get("name")?.asString ?: "take",
            root.get("dimension")?.asString ?: "minecraft:overworld",
            origin.get("x")?.asDouble ?: 0.0,
            origin.get("y")?.asDouble ?: 0.0,
            origin.get("z")?.asDouble ?: 0.0,
            origin.get("yaw")?.asFloat ?: 0f,
            root.get("radius")?.asDouble ?: 0.0,
            root.get("duration")?.asInt ?: 0,
            root.get("recordedAt")?.asLong ?: 0L,
            root.get("recorder")?.asString ?: "",
            root.getAsJsonArray("mods")?.map { it.asString } ?: emptyList(),
        )
    }

    private fun body(take: TakeModel): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(java.io.BufferedOutputStream(DeflaterOutputStream(bytes, Deflater(6), 1 shl 16), 1 shl 16)).use { out ->
            out.writeInt(take.actors.size)
            for (actor in take.actors) writeActor(out, actor)
            writeBlocks(out, take.blocks)
            out.writeInt(take.sounds.size)
            var last = 0
            for (s in take.sounds) {
                writeVar(out, s.tick - last)
                last = s.tick
                out.writeUTF(s.sound)
                out.writeUTF(s.source)
                out.writeInt(s.actor)
                out.writeDouble(s.x)
                out.writeDouble(s.y)
                out.writeDouble(s.z)
                out.writeFloat(s.volume)
                out.writeFloat(s.pitch)
                out.writeLong(s.seed)
            }
            out.writeInt(take.particles.size)
            last = 0
            for (p in take.particles) {
                writeVar(out, p.tick - last)
                last = p.tick
                out.writeUTF(p.type)
                writeVar(out, p.payload.size)
                out.write(p.payload)
                out.writeBoolean(p.force)
                out.writeDouble(p.x)
                out.writeDouble(p.y)
                out.writeDouble(p.z)
                out.writeFloat(p.dx.toFloat())
                out.writeFloat(p.dy.toFloat())
                out.writeFloat(p.dz.toFloat())
            }
            out.writeInt(take.levelEvents.size)
            last = 0
            for (e in take.levelEvents) {
                writeVar(out, e.tick - last)
                last = e.tick
                out.writeInt(e.type)
                out.writeLong(e.pos)
                out.writeInt(e.data)
            }
            val env = take.environment
            out.writeInt(env.size)
            for (i in 0 until env.size) {
                out.writeInt(env.ticks[i])
                out.writeLong(env.dayTime[i])
                out.writeFloat(env.rain[i])
                out.writeFloat(env.thunder[i])
            }
        }
        return bytes.toByteArray()
    }

    private fun writeActor(out: DataOutputStream, actor: TakeActor) {
        out.writeInt(actor.id)
        val frames = actor.frames
        writeVar(out, frames)
        var px = 0.0
        var py = 0.0
        var pz = 0.0
        for (i in 0 until frames) {
            val x = actor.positions[i * 3]
            val y = actor.positions[i * 3 + 1]
            val z = actor.positions[i * 3 + 2]
            if (i == 0) {
                out.writeDouble(x)
                out.writeDouble(y)
                out.writeDouble(z)
                px = x
                py = y
                pz = z
            } else {
                val dx = (x - px).toFloat()
                val dy = (y - py).toFloat()
                val dz = (z - pz).toFloat()
                out.writeFloat(dx)
                out.writeFloat(dy)
                out.writeFloat(dz)
                px += dx.toDouble()
                py += dy.toDouble()
                pz += dz.toDouble()
            }
        }
        for (i in 0 until frames * 4) out.writeFloat(actor.rotations[i])
        writeVar(out, actor.data.size)
        for ((id, channel) in actor.data) {
            writeVar(out, id)
            writeChannel(out, channel) { value ->
                writeVar(out, value.size)
                out.write(value)
            }
        }
        writeVar(out, actor.equipment.size)
        for ((slot, channel) in actor.equipment) {
            writeVar(out, slot)
            writeChannel(out, channel) { out.writeUTF(it) }
        }
        writeChannel(out, actor.vehicle) { out.writeInt(it) }
        val events = actor.events
        writeVar(out, events.size)
        var last = 0
        for (i in 0 until events.size) {
            writeVar(out, events.ticks[i] - last)
            last = events.ticks[i]
            writeVar(out, events.types[i])
            out.writeInt(events.values[i])
        }
    }

    private inline fun <T> writeChannel(out: DataOutputStream, channel: TakeChannel<T>, value: (T) -> Unit) {
        writeVar(out, channel.size)
        var last = 0
        for (i in 0 until channel.size) {
            writeVar(out, channel.ticks[i] - last)
            last = channel.ticks[i]
            value(channel.values[i])
        }
    }

    private fun writeBlocks(out: DataOutputStream, blocks: TakeBlocks) {
        writeVar(out, blocks.palette.size)
        blocks.palette.forEach { out.writeUTF(it) }
        writeVar(out, blocks.size)
        for (i in 0 until blocks.size) {
            out.writeLong(blocks.positions[i])
            writeVar(out, blocks.initial[i])
            writeChannel(out, blocks.changes[i]) { writeVar(out, it) }
        }
        val breaks = blocks.breaks
        writeVar(out, breaks.size)
        var last = 0
        for (i in 0 until breaks.size) {
            writeVar(out, breaks.ticks[i] - last)
            last = breaks.ticks[i]
            out.writeInt(breaks.actors[i])
            out.writeLong(breaks.positions[i])
            out.writeByte(breaks.progress[i])
        }
    }

    private fun readBody(input: DataInputStream, header: TakeHeader, metas: JsonArray, thumbnail: ByteArray?): TakeModel {
        val metaById = HashMap<Int, JsonObject>()
        for (element in metas) {
            val o = element.asJsonObject
            metaById[o.get("id").asInt] = o
        }
        val actorCount = input.readInt()
        val actors = ArrayList<TakeActor>(actorCount)
        repeat(actorCount) { actors += readActor(input, metaById) }
        val blocks = readBlocks(input)
        val sounds = ArrayList<TakeSound>()
        var last = 0
        repeat(input.readInt()) {
            last += readVar(input)
            sounds += TakeSound(
                last, input.readUTF(), input.readUTF(), input.readInt(),
                input.readDouble(), input.readDouble(), input.readDouble(),
                input.readFloat(), input.readFloat(), input.readLong(),
            )
        }
        val particles = ArrayList<TakeParticle>()
        last = 0
        repeat(input.readInt()) {
            last += readVar(input)
            val type = input.readUTF()
            val payload = ByteArray(readVar(input))
            input.readFully(payload)
            val force = input.readBoolean()
            particles += TakeParticle(
                last, type, payload, force,
                input.readDouble(), input.readDouble(), input.readDouble(),
                input.readFloat().toDouble(), input.readFloat().toDouble(), input.readFloat().toDouble(),
            )
        }
        val levelEvents = ArrayList<TakeLevelEvent>()
        last = 0
        repeat(input.readInt()) {
            last += readVar(input)
            levelEvents += TakeLevelEvent(last, input.readInt(), input.readLong(), input.readInt())
        }
        val envCount = input.readInt()
        val envTicks = IntArray(envCount)
        val envDay = LongArray(envCount)
        val envRain = FloatArray(envCount)
        val envThunder = FloatArray(envCount)
        for (i in 0 until envCount) {
            envTicks[i] = input.readInt()
            envDay[i] = input.readLong()
            envRain[i] = input.readFloat()
            envThunder[i] = input.readFloat()
        }
        return TakeModel(
            header, actors, blocks, sounds, particles, levelEvents,
            TakeEnvironment(envTicks, envDay, envRain, envThunder), thumbnail,
        )
    }

    private fun readActor(input: DataInputStream, metas: Map<Int, JsonObject>): TakeActor {
        val id = input.readInt()
        val meta = metas[id] ?: throw SmeReplayException("actor $id has no header entry")
        val frames = readVar(input)
        val positions = DoubleArray(frames * 3)
        var px = 0.0
        var py = 0.0
        var pz = 0.0
        for (i in 0 until frames) {
            if (i == 0) {
                px = input.readDouble()
                py = input.readDouble()
                pz = input.readDouble()
            } else {
                px += input.readFloat().toDouble()
                py += input.readFloat().toDouble()
                pz += input.readFloat().toDouble()
            }
            positions[i * 3] = px
            positions[i * 3 + 1] = py
            positions[i * 3 + 2] = pz
        }
        val rotations = FloatArray(frames * 4)
        for (i in 0 until frames * 4) rotations[i] = input.readFloat()
        val data = LinkedHashMap<Int, TakeChannel<ByteArray>>()
        repeat(readVar(input)) {
            val key = readVar(input)
            data[key] = readChannel(input) {
                val value = ByteArray(readVar(input))
                input.readFully(value)
                value
            }
        }
        val equipment = LinkedHashMap<Int, TakeChannel<String>>()
        repeat(readVar(input)) {
            val slot = readVar(input)
            equipment[slot] = readChannel(input) { input.readUTF() }
        }
        val vehicle = readChannel(input) { input.readInt() }
        val eventCount = readVar(input)
        val ticks = IntArray(eventCount)
        val types = IntArray(eventCount)
        val values = IntArray(eventCount)
        var last = 0
        for (i in 0 until eventCount) {
            last += readVar(input)
            ticks[i] = last
            types[i] = readVar(input)
            values[i] = input.readInt()
        }
        val profile = meta.getAsJsonObject("profile")?.let { p ->
            TakeProfile(
                p.get("id")?.asString ?: "", p.get("name")?.asString ?: "",
                p.get("textures")?.asString, p.get("signature")?.asString,
            )
        }
        return TakeActor(
            id,
            meta.get("type")?.asString ?: "minecraft:pig",
            if (meta.get("kind")?.asString == "player") TakeActorKind.PLAYER else TakeActorKind.ENTITY,
            meta.get("name")?.takeIf { !it.isJsonNull }?.asString,
            profile,
            meta.get("nbt")?.asString ?: "{}",
            meta.get("spawn")?.asInt ?: 0,
            meta.get("end")?.asInt ?: 0,
            meta.get("died")?.asBoolean ?: false,
            positions, rotations, data, equipment, vehicle,
            TakeEvents(ticks, types, values),
        )
    }

    private inline fun <T> readChannel(input: DataInputStream, value: () -> T): TakeChannel<T> {
        val count = readVar(input)
        val ticks = IntArray(count)
        val values = ArrayList<T>(count)
        var last = 0
        for (i in 0 until count) {
            last += readVar(input)
            ticks[i] = last
            values += value()
        }
        return TakeChannel(ticks, values)
    }

    private fun readBlocks(input: DataInputStream): TakeBlocks {
        val palette = ArrayList<String>()
        repeat(readVar(input)) { palette += input.readUTF() }
        val count = readVar(input)
        val positions = LongArray(count)
        val initial = IntArray(count)
        val changes = ArrayList<TakeChannel<Int>>(count)
        for (i in 0 until count) {
            positions[i] = input.readLong()
            initial[i] = readVar(input)
            changes += readChannel(input) { readVar(input) }
        }
        val breakCount = readVar(input)
        val ticks = IntArray(breakCount)
        val actors = IntArray(breakCount)
        val breakPositions = LongArray(breakCount)
        val progress = IntArray(breakCount)
        var last = 0
        for (i in 0 until breakCount) {
            last += readVar(input)
            ticks[i] = last
            actors[i] = input.readInt()
            breakPositions[i] = input.readLong()
            progress[i] = input.readByte().toInt()
        }
        return TakeBlocks(palette, positions, initial, changes, TakeBreaks(ticks, actors, breakPositions, progress))
    }

    private fun writeVar(out: DataOutputStream, value: Int) {
        var v = value
        while (v and 0x7F.inv() != 0) {
            out.writeByte((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.writeByte(v)
    }

    private fun readVar(input: DataInputStream): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = input.readUnsignedByte()
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 35) throw SmeReplayException("varint is too long")
        }
    }
}

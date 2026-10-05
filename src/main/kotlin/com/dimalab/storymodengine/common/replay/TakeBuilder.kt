package com.dimalab.storymodengine.common.replay

class TakeActorBuilder(
    val id: Int,
    val type: String,
    val kind: TakeActorKind,
    val name: String?,
    val profile: TakeProfile?,
    val nbt: String,
    val spawnTick: Int,
) {
    private var positions = DoubleArray(64 * 3)
    private var rotations = FloatArray(64 * 4)
    private var frames = 0
    private val data = HashMap<Int, TakeChannel.Builder<ByteArray>>()
    private val lastData = HashMap<Int, ByteArray>()
    private val equipment = HashMap<Int, TakeChannel.Builder<String>>()
    private val lastEquipment = HashMap<Int, String>()
    private val vehicle = TakeChannel.Builder<Int>()
    private var lastVehicle = Int.MIN_VALUE
    private val events = TakeEvents.Builder()
    var endTick = -1
    var died = false

    fun frame(x: Double, y: Double, z: Double, yaw: Float, pitch: Float, headYaw: Float, bodyYaw: Float) {
        if ((frames + 1) * 3 > positions.size) positions = positions.copyOf(positions.size * 2)
        if ((frames + 1) * 4 > rotations.size) rotations = rotations.copyOf(rotations.size * 2)
        positions[frames * 3] = x
        positions[frames * 3 + 1] = y
        positions[frames * 3 + 2] = z
        rotations[frames * 4] = yaw
        rotations[frames * 4 + 1] = pitch
        rotations[frames * 4 + 2] = headYaw
        rotations[frames * 4 + 3] = bodyYaw
        frames++
    }

    fun data(tick: Int, id: Int, bytes: ByteArray) {
        val last = lastData[id]
        if (last != null && last.contentEquals(bytes)) return
        lastData[id] = bytes
        data.getOrPut(id) { TakeChannel.Builder() }.add(tick, bytes)
    }

    fun equipment(tick: Int, slot: Int, item: String) {
        val last = lastEquipment[slot]
        if (last == item || (last == null && item.isEmpty())) return
        lastEquipment[slot] = item
        equipment.getOrPut(slot) { TakeChannel.Builder() }.add(tick, item)
    }

    fun vehicle(tick: Int, actor: Int) {
        if (actor == lastVehicle || (lastVehicle == Int.MIN_VALUE && actor < 0)) return
        lastVehicle = actor
        vehicle.add(tick, actor)
    }

    fun event(tick: Int, type: Int, value: Int) = events.add(tick, type, value)

    fun build(defaultEnd: Int): TakeActor = TakeActor(
        id, type, kind, name, profile, nbt, spawnTick, if (endTick < 0) defaultEnd else endTick, died,
        positions.copyOf(frames * 3), rotations.copyOf(frames * 4),
        data.mapValues { it.value.build() }, equipment.mapValues { it.value.build() }, vehicle.build(), events.build(),
    )
}

class TakeBuilder(
    val name: String,
    val dimension: String,
    val originX: Double,
    val originY: Double,
    val originZ: Double,
    val originYaw: Float,
    val radius: Double,
    val recorder: String,
    val mods: List<String>,
) {
    val recordedAt = System.currentTimeMillis()
    private val actors = ArrayList<TakeActorBuilder>()
    private val palette = ArrayList<String>()
    private val paletteIndex = HashMap<String, Int>()
    private val blockIndex = HashMap<Long, Int>()
    private val blockPositions = ArrayList<Long>()
    private val blockInitial = ArrayList<Int>()
    private val blockChanges = ArrayList<TakeChannel.Builder<Int>>()
    private val breakTicks = ArrayList<Int>()
    private val breakActors = ArrayList<Int>()
    private val breakPositions = ArrayList<Long>()
    private val breakProgress = ArrayList<Int>()
    private val sounds = ArrayList<TakeSound>()
    private val particles = ArrayList<TakeParticle>()
    private val levelEvents = ArrayList<TakeLevelEvent>()
    private val envTicks = ArrayList<Int>()
    private val envDay = ArrayList<Long>()
    private val envRain = ArrayList<Float>()
    private val envThunder = ArrayList<Float>()
    var thumbnail: ByteArray? = null
    private var nextId = 1

    val actorCount: Int get() = actors.size
    val eventCount: Int get() = sounds.size + particles.size + levelEvents.size + blockChanges.size

    fun actor(type: String, kind: TakeActorKind, name: String?, profile: TakeProfile?, nbt: String, tick: Int): TakeActorBuilder =
        TakeActorBuilder(nextId++, type, kind, name, profile, nbt, tick).also { actors += it }

    private fun paletteId(state: String): Int = paletteIndex.getOrPut(state) {
        palette += state
        palette.size - 1
    }

    fun block(tick: Int, pos: Long, oldState: String, newState: String) {
        if (oldState == newState) return
        val index = blockIndex.getOrPut(pos) {
            blockPositions += pos
            blockInitial += paletteId(oldState)
            blockChanges += TakeChannel.Builder()
            blockPositions.size - 1
        }
        blockChanges[index].add(tick, paletteId(newState))
    }

    fun breakProgress(tick: Int, actor: Int, pos: Long, progress: Int) {
        breakTicks += tick
        breakActors += actor
        breakPositions += pos
        breakProgress += progress
    }

    fun sound(sound: TakeSound) {
        sounds += sound
    }

    fun particle(particle: TakeParticle) {
        particles += particle
    }

    fun levelEvent(event: TakeLevelEvent) {
        levelEvents += event
    }

    fun environment(tick: Int, dayTime: Long, rain: Float, thunder: Float) {
        envTicks += tick
        envDay += dayTime
        envRain += rain
        envThunder += thunder
    }

    fun build(durationTicks: Int): TakeModel {
        val header = TakeHeader(name, dimension, originX, originY, originZ, originYaw, radius, durationTicks, recordedAt, recorder, mods)
        val breaks = TakeBreaks(breakTicks.toIntArray(), breakActors.toIntArray(), breakPositions.toLongArray(), breakProgress.toIntArray())
        val blocks = TakeBlocks(ArrayList(palette), blockPositions.toLongArray(), blockInitial.toIntArray(), blockChanges.map { it.build() }, breaks)
        val environment = TakeEnvironment(envTicks.toIntArray(), envDay.toLongArray(), envRain.toFloatArray(), envThunder.toFloatArray())
        return TakeModel(
            header, actors.map { it.build(durationTicks) }, blocks,
            sounds.sortedBy { it.tick }, particles.sortedBy { it.tick }, levelEvents.sortedBy { it.tick },
            environment, thumbnail,
        )
    }
}

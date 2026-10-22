package com.dimalab.storymodengine.common.replay

class TakeProfile(
    @JvmField val id: String,
    @JvmField val name: String,
    @JvmField val textures: String?,
    @JvmField val signature: String?,
)

enum class TakeActorKind { PLAYER, ENTITY }

class TakeChannel<T>(@JvmField val ticks: IntArray, @JvmField val values: List<T>) {

    val size: Int get() = ticks.size

    fun indexAt(tick: Int): Int {
        var low = 0
        var high = ticks.size - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (ticks[mid] <= tick) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    fun at(tick: Int): T? = indexAt(tick).let { if (it < 0) null else values[it] }

    fun changedBetween(fromExclusive: Int, toInclusive: Int): Boolean {
        val index = indexAt(toInclusive)
        return index >= 0 && ticks[index] > fromExclusive
    }

    class Builder<T> {
        private var ticks = IntArray(8)
        private val values = ArrayList<T>()

        fun add(tick: Int, value: T) {
            if (values.size == ticks.size) ticks = ticks.copyOf(ticks.size * 2)
            ticks[values.size] = tick
            values += value
        }

        fun build(): TakeChannel<T> = TakeChannel(ticks.copyOf(values.size), ArrayList(values))
    }
}

class TakeEvents(@JvmField val ticks: IntArray, @JvmField val types: IntArray, @JvmField val values: IntArray) {

    val size: Int get() = ticks.size

    fun firstAtOrAfter(tick: Int): Int {
        var low = 0
        var high = ticks.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (ticks[mid] < tick) low = mid + 1 else high = mid
        }
        return low
    }

    class Builder {
        private var ticks = IntArray(8)
        private var types = IntArray(8)
        private var values = IntArray(8)
        private var count = 0

        fun add(tick: Int, type: Int, value: Int) {
            if (count == ticks.size) {
                ticks = ticks.copyOf(count * 2)
                types = types.copyOf(count * 2)
                values = values.copyOf(count * 2)
            }
            ticks[count] = tick
            types[count] = type
            values[count] = value
            count++
        }

        fun build() = TakeEvents(ticks.copyOf(count), types.copyOf(count), values.copyOf(count))
    }

    companion object {
        const val SWING = 1
        const val HURT = 2
        const val ENTITY_EVENT = 3
        const val ANIMATE = 4
        const val LOCOMOTION = 5
        const val MANTLE = 6

        @JvmField
        val EMPTY = TakeEvents(IntArray(0), IntArray(0), IntArray(0))
    }
}

class TakeActor(
    @JvmField val id: Int,
    @JvmField val type: String,
    @JvmField val kind: TakeActorKind,
    @JvmField val name: String?,
    @JvmField val profile: TakeProfile?,
    @JvmField val nbt: String,
    @JvmField val spawnTick: Int,
    @JvmField val endTick: Int,
    @JvmField val died: Boolean,
    @JvmField val positions: DoubleArray,
    @JvmField val rotations: FloatArray,
    @JvmField val data: Map<Int, TakeChannel<ByteArray>>,
    @JvmField val equipment: Map<Int, TakeChannel<String>>,
    @JvmField val vehicle: TakeChannel<Int>,
    @JvmField val events: TakeEvents,
) {

    val frames: Int get() = positions.size / 3

    fun alive(tick: Int): Boolean = tick >= spawnTick && tick < endTick && frames > 0

    fun frame(tick: Int): Int = (tick - spawnTick).coerceIn(0, (frames - 1).coerceAtLeast(0))

    fun x(tick: Int): Double = positions[frame(tick) * 3]
    fun y(tick: Int): Double = positions[frame(tick) * 3 + 1]
    fun z(tick: Int): Double = positions[frame(tick) * 3 + 2]
    fun yaw(tick: Int): Float = rotations[frame(tick) * 4]
    fun pitch(tick: Int): Float = rotations[frame(tick) * 4 + 1]
    fun headYaw(tick: Int): Float = rotations[frame(tick) * 4 + 2]
    fun bodyYaw(tick: Int): Float = rotations[frame(tick) * 4 + 3]

    val label: String get() = name?.takeIf { it.isNotBlank() } ?: profile?.name ?: type.substringAfter(':')
}

class TakeBlocks(
    @JvmField val palette: List<String>,
    @JvmField val positions: LongArray,
    @JvmField val initial: IntArray,
    @JvmField val changes: List<TakeChannel<Int>>,
    @JvmField val breaks: TakeBreaks,
) {
    val size: Int get() = positions.size

    fun stateAt(index: Int, tick: Int): Int = changes[index].at(tick) ?: initial[index]

    companion object {
        @JvmField
        val EMPTY = TakeBlocks(emptyList(), LongArray(0), IntArray(0), emptyList(), TakeBreaks.EMPTY)
    }
}

class TakeBreaks(
    @JvmField val ticks: IntArray,
    @JvmField val actors: IntArray,
    @JvmField val positions: LongArray,
    @JvmField val progress: IntArray,
) {
    val size: Int get() = ticks.size

    companion object {
        @JvmField
        val EMPTY = TakeBreaks(IntArray(0), IntArray(0), LongArray(0), IntArray(0))
    }
}

class TakeSound(
    @JvmField val tick: Int,
    @JvmField val sound: String,
    @JvmField val source: String,
    @JvmField val actor: Int,
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val z: Double,
    @JvmField val volume: Float,
    @JvmField val pitch: Float,
    @JvmField val seed: Long,
)

class TakeParticle(
    @JvmField val tick: Int,
    @JvmField val type: String,
    @JvmField val payload: ByteArray,
    @JvmField val force: Boolean,
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val z: Double,
    @JvmField val dx: Double,
    @JvmField val dy: Double,
    @JvmField val dz: Double,
)

class TakeLevelEvent(
    @JvmField val tick: Int,
    @JvmField val type: Int,
    @JvmField val pos: Long,
    @JvmField val data: Int,
)

class TakeEnvironment(
    @JvmField val ticks: IntArray,
    @JvmField val dayTime: LongArray,
    @JvmField val rain: FloatArray,
    @JvmField val thunder: FloatArray,
) {
    val size: Int get() = ticks.size

    private fun index(tick: Int): Int {
        var low = 0
        var high = ticks.size - 1
        var found = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (ticks[mid] <= tick) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    fun dayTimeAt(tick: Int, partial: Float): Long {
        if (ticks.isEmpty()) return 0L
        val index = index(tick)
        val base = dayTime[index]
        val elapsed = tick - ticks[index] + partial.toDouble()
        val segment = if (index + 1 < ticks.size) index else index - 1
        if (segment < 0) return base
        val span = ticks[segment + 1] - ticks[segment]
        if (span <= 0) return base
        val rate = (dayTime[segment + 1] - dayTime[segment]).toDouble() / span
        if (rate < 0.0 || rate > 100.0) return base
        return base + Math.round(elapsed * rate)
    }

    fun rainAt(tick: Int): Float = if (ticks.isEmpty()) 0f else rain[index(tick)]
    fun thunderAt(tick: Int): Float = if (ticks.isEmpty()) 0f else thunder[index(tick)]

    companion object {
        @JvmField
        val EMPTY = TakeEnvironment(IntArray(0), LongArray(0), FloatArray(0), FloatArray(0))
    }
}

class TakeHeader(
    @JvmField val name: String,
    @JvmField val dimension: String,
    @JvmField val originX: Double,
    @JvmField val originY: Double,
    @JvmField val originZ: Double,
    @JvmField val originYaw: Float,
    @JvmField val radius: Double,
    @JvmField val durationTicks: Int,
    @JvmField val recordedAt: Long,
    @JvmField val recorder: String,
    @JvmField val mods: List<String>,
)

class TakeModel(
    @JvmField val header: TakeHeader,
    @JvmField val actors: List<TakeActor>,
    @JvmField val blocks: TakeBlocks,
    @JvmField val sounds: List<TakeSound>,
    @JvmField val particles: List<TakeParticle>,
    @JvmField val levelEvents: List<TakeLevelEvent>,
    @JvmField val environment: TakeEnvironment,
    @JvmField val thumbnail: ByteArray?,
) {
    val durationTicks: Int get() = header.durationTicks

    fun actor(id: Int): TakeActor? = actors.firstOrNull { it.id == id }

    fun soundsFrom(fromExclusive: Int, toInclusive: Int): List<TakeSound> = window(sounds, fromExclusive, toInclusive) { it.tick }
    fun particlesFrom(fromExclusive: Int, toInclusive: Int): List<TakeParticle> = window(particles, fromExclusive, toInclusive) { it.tick }
    fun levelEventsFrom(fromExclusive: Int, toInclusive: Int): List<TakeLevelEvent> = window(levelEvents, fromExclusive, toInclusive) { it.tick }

    private inline fun <T> window(list: List<T>, fromExclusive: Int, toInclusive: Int, tick: (T) -> Int): List<T> {
        if (list.isEmpty() || toInclusive <= fromExclusive) return emptyList()
        var low = 0
        var high = list.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (tick(list[mid]) <= fromExclusive) low = mid + 1 else high = mid
        }
        var end = low
        while (end < list.size && tick(list[end]) <= toInclusive) end++
        return if (end == low) emptyList() else list.subList(low, end)
    }
}

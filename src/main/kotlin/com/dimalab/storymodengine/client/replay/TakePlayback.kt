package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.client.model.locomotion.LocomotionClient
import com.dimalab.storymodengine.client.model.locomotion.MantleClient
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.replay.TakeActor
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeEvents
import com.dimalab.storymodengine.common.replay.TakeModel
import com.dimalab.storymodengine.common.replay.TakeSound
import io.netty.buffer.Unpooled
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance
import net.minecraft.commands.arguments.blocks.BlockStateParser
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleType
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.TagParser
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.state.BlockState
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

data class TakeTransform(
    @JvmField val pivotX: Double,
    @JvmField val pivotY: Double,
    @JvmField val pivotZ: Double,
    @JvmField val targetX: Double,
    @JvmField val targetY: Double,
    @JvmField val targetZ: Double,
    @JvmField val yaw: Float,
) {
    private val radians = Math.toRadians(yaw.toDouble())
    private val cosY = cos(radians)
    private val sinY = sin(radians)

    val identity: Boolean get() = pivotX == targetX && pivotY == targetY && pivotZ == targetZ && Mth.wrapDegrees(yaw) == 0f

    val blockRotation: Rotation?
        get() {
            val steps = yaw / 90f
            val rounded = Math.round(steps)
            if (Math.abs(steps - rounded) > 0.001f) return null
            return when (((rounded % 4) + 4) % 4) {
                0 -> Rotation.NONE
                1 -> Rotation.CLOCKWISE_90
                2 -> Rotation.CLOCKWISE_180
                else -> Rotation.COUNTERCLOCKWISE_90
            }
        }

    fun x(x: Double, z: Double): Double {
        val dx = x - pivotX
        val dz = z - pivotZ
        return targetX + dx * cosY - dz * sinY
    }

    fun y(y: Double): Double = y - pivotY + targetY

    fun z(x: Double, z: Double): Double {
        val dx = x - pivotX
        val dz = z - pivotZ
        return targetZ + dx * sinY + dz * cosY
    }

    fun vx(x: Double, z: Double): Double = x * cosY - z * sinY
    fun vz(x: Double, z: Double): Double = x * sinY + z * cosY

    fun block(pos: Long): BlockPos {
        val p = BlockPos.of(pos)
        val cx = x(p.x + 0.5, p.z + 0.5)
        val cz = z(p.x + 0.5, p.z + 0.5)
        return BlockPos(Mth.floor(cx), Mth.floor(y(p.y.toDouble()) + 0.0001), Mth.floor(cz))
    }

    companion object {
        @JvmField
        val IDENTITY = TakeTransform(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0f)
    }
}

class PuppetPose(
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val z: Double,
    @JvmField val yaw: Float,
    @JvmField val pitch: Float,
    @JvmField val headYaw: Float,
    @JvmField val bodyYaw: Float,
)

data class TakeOptions(
    @JvmField val transform: TakeTransform = TakeTransform.IDENTITY,
    @JvmField val only: Int = -1,
    @JvmField val excluded: Set<Int> = emptySet(),
    @JvmField val blocks: Boolean = true,
    @JvmField val sounds: Boolean = true,
    @JvmField val particles: Boolean = true,
    @JvmField val environment: Boolean = false,
    @JvmField val hideLive: Boolean = true,
    @JvmField val volume: Float = 1f,
)

class TakePlayback(val id: ResourceLocation, val owner: String, options: TakeOptions = TakeOptions(), preset: TakeModel? = null) {

    private class Puppet(val actor: TakeActor, val entity: Entity) {
        var appliedTick = Int.MIN_VALUE
        val dataIndex = HashMap<Int, Int>()
        val equipmentIndex = HashMap<Int, Int>()
        var vehicleIndex = -2
    }

    var options: TakeOptions = options
        set(value) {
            if (field == value) return
            val changed = field.transform != value.transform || field.blocks != value.blocks || field.excluded != value.excluded
            field = value
            if (changed) resetWorld()
        }

    var model: TakeModel? = null
        private set
    var failure: String? = null
        private set
    private var requested = false
    private val puppets = HashMap<Int, Puppet>()
    private var level: ClientLevel? = null
    private var lastTick = Int.MIN_VALUE
    private var targetTick = 0
    private var targetPlaying = false
    private var hasTarget = false
    private val liveBlocks = HashMap<BlockPos, BlockState>()
    private val appliedBlocks = HashMap<Int, Int>()
    private val stateCache = HashMap<Int, BlockState?>()
    private val stackCache = HashMap<String, ItemStack>()
    private val breakIds = HashSet<Pair<Int, BlockPos>>()
    private var environmentSaved = false
    private var savedDayTime = 0L
    private var savedRain = 0f
    private var savedThunder = 0f
    var closed = false
        private set

    var poseOverride: ((TakeActor, Int) -> PuppetPose?)? = null
    var onSpawn: ((TakeActor, Entity) -> Unit)? = null

    val ready: Boolean get() = model != null
    val durationTicks: Int get() = model?.durationTicks ?: 0

    init {
        if (preset != null) {
            model = preset
            requested = true
        }
        ensureLoaded()
        registry += this
    }

    private fun ensureLoaded() {
        if (requested) return
        requested = true
        TakeLibrary.load(id).whenComplete { take, error ->
            Minecraft.getInstance().execute {
                if (closed) return@execute
                if (error != null) {
                    failure = (error.cause ?: error).message ?: error.toString()
                } else {
                    model = take
                }
            }
        }
    }

    fun request(tick: Int, playing: Boolean) {
        targetTick = tick
        targetPlaying = playing
        hasTarget = true
    }

    fun puppetOf(actorId: Int): Entity? = puppets[actorId]?.entity

    internal fun tickStart() {
        if (closed || !hasTarget) return
        val take = model ?: return
        val currentLevel = Minecraft.getInstance().level ?: return
        if (level !== currentLevel) {
            removePuppets()
            liveBlocks.clear()
            appliedBlocks.clear()
            level = currentLevel
            lastTick = Int.MIN_VALUE
        }
        val tick = targetTick.coerceIn(0, take.durationTicks)
        val forward = targetPlaying && lastTick != Int.MIN_VALUE && tick > lastTick && tick - lastTick <= 4
        ReplayHooks.applying++
        try {
            for (actor in take.actors) {
                if (actor.id in options.excluded || (options.only >= 0 && actor.id != options.only) || !actor.alive(tick)) {
                    puppets.remove(actor.id)?.let { remove(it) }
                    continue
                }
                val puppet = puppets[actor.id] ?: spawn(currentLevel, actor)?.also { puppets[actor.id] = it } ?: continue
                drive(puppet, tick, forward)
            }
            applyVehicles(tick)
            if (options.blocks) applyBlocks(currentLevel, take, tick)
            if (forward) {
                applyEvents(currentLevel, take, lastTick, tick)
            }
            if (options.environment) applyEnvironment(currentLevel, take, tick)
        } catch (e: Exception) {
            EngineLog.channel("Replay").error("Ошибка воспроизведения дубля $id", e)
        } finally {
            ReplayHooks.applying--
        }
        lastTick = tick
    }

    internal fun tickEnd() {
        if (closed || !hasTarget) return
        if (model == null) return
        if (lastTick == Int.MIN_VALUE) tickStart()
        val tick = lastTick
        if (tick == Int.MIN_VALUE) return
        for (puppet in puppets.values) {
            val actor = puppet.actor
            val entity = puppet.entity
            val now = pose(actor, tick)
            val before = pose(actor, (tick - 1).coerceAtLeast(actor.spawnTick))
            entity.yRot = now.yaw
            entity.yRotO = before.yaw
            entity.xRot = now.pitch
            entity.xRotO = before.pitch
            if (entity is LivingEntity) {
                entity.yHeadRot = now.headYaw
                entity.yHeadRotO = before.headYaw
                entity.yBodyRot = now.bodyYaw
                entity.yBodyRotO = before.bodyYaw
            }
        }
    }

    private fun recordedPose(actor: TakeActor, tick: Int): PuppetPose {
        val transform = options.transform
        val ax = actor.x(tick)
        val az = actor.z(tick)
        return PuppetPose(
            transform.x(ax, az), transform.y(actor.y(tick)), transform.z(ax, az),
            actor.yaw(tick) + transform.yaw, actor.pitch(tick),
            actor.headYaw(tick) + transform.yaw, actor.bodyYaw(tick) + transform.yaw,
        )
    }

    private fun pose(actor: TakeActor, tick: Int): PuppetPose = poseOverride?.invoke(actor, tick) ?: recordedPose(actor, tick)

    private fun spawn(level: ClientLevel, actor: TakeActor): Puppet? {
        val entity = try {
            if (actor.kind == TakeActorKind.PLAYER) {
                ReplayPlayer.create(level, actor.profile)
            } else {
                val type = EntityType.byString(actor.type).orElse(null) ?: run {
                    warnOnce("Тип сущности ${actor.type} не найден — актёр «${actor.label}» пропущен")
                    return null
                }
                val created = type.create(level) ?: return null
                try {
                    val tag = TagParser.parseTag(actor.nbt)
                    created.load(tag)
                } catch (e: Exception) {
                    Unit
                }
                created.uuid = UUID.randomUUID()
                (created as? Mob)?.isNoAi = true
                created
            }
        } catch (e: Exception) {
            warnOnce("Не удалось создать «${actor.label}» (${actor.type}): ${e.message}")
            return null
        }
        val tickNow = targetTick.coerceIn(actor.spawnTick, (actor.endTick - 1).coerceAtLeast(actor.spawnTick))
        val start = pose(actor, tickNow)
        entity.id = nextPuppetId()
        entity.noPhysics = true
        try {
            onSpawn?.invoke(actor, entity)
        } catch (e: Exception) {
            warnOnce("Настройка «${actor.label}» не применилась: ${e.message}")
        }
        entity.moveTo(start.x, start.y, start.z, start.yaw, start.pitch)
        entity.setOldPosAndRot()
        if (entity is LivingEntity) {
            entity.yHeadRot = start.headYaw
            entity.yBodyRot = start.bodyYaw
        }
        if (entity is ReplayPlayer) level.addPlayer(entity.id, entity) else level.putNonPlayerEntity(entity.id, entity)
        val puppet = Puppet(actor, entity)
        puppetIds += entity.id
        return puppet
    }

    private fun drive(puppet: Puppet, tick: Int, forward: Boolean) {
        val actor = puppet.actor
        val entity = puppet.entity
        val now = pose(actor, tick)
        val continuous = forward && puppet.appliedTick != Int.MIN_VALUE && tick - puppet.appliedTick in 1..4
        if (continuous) {
            entity.lerpTo(now.x, now.y, now.z, now.yaw, now.pitch, 1, false)
            entity.lerpHeadTo(now.headYaw, 1)
        } else if (puppet.appliedTick != tick) {
            entity.moveTo(now.x, now.y, now.z, now.yaw, now.pitch)
            entity.setOldPosAndRot()
            if (entity is LivingEntity) {
                entity.yHeadRot = now.headYaw
                entity.yHeadRotO = entity.yHeadRot
                entity.yBodyRot = now.bodyYaw
                entity.yBodyRotO = entity.yBodyRot
                entity.walkAnimation.setSpeed(0f)
            }
        }
        applyData(puppet, tick)
        applyEquipment(puppet, tick)
        if (continuous) applyActorEvents(puppet, puppet.appliedTick, tick)
        puppet.appliedTick = tick
    }

    private fun applyData(puppet: Puppet, tick: Int) {
        val values = ArrayList<SynchedEntityData.DataValue<*>>()
        for ((key, channel) in puppet.actor.data) {
            val index = channel.indexAt(tick)
            if (index < 0 || puppet.dataIndex[key] == index) continue
            puppet.dataIndex[key] = index
            try {
                val buffer = FriendlyByteBuf(Unpooled.wrappedBuffer(channel.values[index]))
                val id = buffer.readUnsignedByte().toInt()
                values += SynchedEntityData.DataValue.read(buffer, id)
            } catch (e: Exception) {
                Unit
            }
        }
        if (values.isEmpty()) return
        try {
            puppet.entity.entityData.assignValues(values)
        } catch (e: Exception) {
            Unit
        }
    }

    private fun applyEquipment(puppet: Puppet, tick: Int) {
        val living = puppet.entity as? LivingEntity ?: return
        val slots = EquipmentSlot.values()
        for ((slot, channel) in puppet.actor.equipment) {
            val index = channel.indexAt(tick)
            val known = puppet.equipmentIndex[slot]
            if (known == index) continue
            puppet.equipmentIndex[slot] = index
            val equipmentSlot = slots.getOrNull(slot) ?: continue
            val stack = if (index < 0) ItemStack.EMPTY else stack(channel.values[index])
            living.setItemSlot(equipmentSlot, stack.copy())
        }
    }

    private fun stack(text: String): ItemStack {
        if (text.isEmpty()) return ItemStack.EMPTY
        return stackCache.getOrPut(text) {
            try {
                ItemStack.of(TagParser.parseTag(text))
            } catch (e: Exception) {
                ItemStack.EMPTY
            }
        }
    }

    private fun applyActorEvents(puppet: Puppet, fromExclusive: Int, toInclusive: Int) {
        val events = puppet.actor.events
        var i = events.firstAtOrAfter(fromExclusive + 1)
        val entity = puppet.entity
        while (i < events.size && events.ticks[i] <= toInclusive) {
            val value = events.values[i]
            when (events.types[i]) {
                TakeEvents.SWING -> (entity as? LivingEntity)?.swing(if (value == 1) InteractionHand.OFF_HAND else InteractionHand.MAIN_HAND, false)
                TakeEvents.HURT -> (entity as? LivingEntity)?.animateHurt(value / 10f)
                TakeEvents.ENTITY_EVENT -> try {
                    entity.handleEntityEvent(value.toByte())
                } catch (e: Exception) {
                    Unit
                }
                TakeEvents.ANIMATE -> Minecraft.getInstance().particleEngine.createTrackingEmitter(
                    entity, if (value == 5) ParticleTypes.ENCHANTED_HIT else ParticleTypes.CRIT,
                )
                TakeEvents.LOCOMOTION -> LocomotionClient.applyRemote(entity.id, value and 15, value shr 4)
                TakeEvents.MANTLE -> (entity as? LivingEntity)?.let { MantleClient.replay(entity.id, value and 15, it.yBodyRot, value shr 4) }
            }
            i++
        }
    }

    private fun applyVehicles(tick: Int) {
        for (puppet in puppets.values) {
            val channel = puppet.actor.vehicle
            val index = channel.indexAt(tick)
            if (index == puppet.vehicleIndex) continue
            puppet.vehicleIndex = index
            val target = if (index < 0) -1 else channel.values[index]
            val vehicle = if (target < 0) null else puppets[target]?.entity
            val entity = puppet.entity
            if (vehicle == null) {
                if (entity.isPassenger) entity.stopRiding()
            } else if (entity.vehicle !== vehicle) {
                entity.startRiding(vehicle, true)
            }
        }
    }

    private fun applyBlocks(level: ClientLevel, take: TakeModel, tick: Int) {
        val blocks = take.blocks
        if (blocks.size == 0) return
        val transform = options.transform
        val rotation = transform.blockRotation ?: run {
            warnOnce("Поворот дубля не кратен 90° — блоки дубля не применяются")
            return
        }
        for (i in 0 until blocks.size) {
            val desired = blocks.stateAt(i, tick)
            if (appliedBlocks[i] == desired) continue
            val pos = transform.block(blocks.positions[i])
            val state = blockState(take, desired)?.rotate(rotation) ?: continue
            if (pos !in liveBlocks) liveBlocks[pos] = level.getBlockState(pos)
            level.setBlock(pos, state, 19)
            appliedBlocks[i] = desired
        }
    }

    private fun blockState(take: TakeModel, index: Int): BlockState? = stateCache.getOrPut(index) {
        val text = take.blocks.palette.getOrNull(index) ?: return@getOrPut null
        try {
            BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), text, false).blockState()
        } catch (e: Exception) {
            null
        }
    }

    private fun applyEvents(level: ClientLevel, take: TakeModel, fromExclusive: Int, toInclusive: Int) {
        val transform = options.transform
        if (options.sounds) {
            for (sound in take.soundsFrom(fromExclusive, toInclusive)) playSound(level, sound)
        }
        if (options.particles) {
            for (particle in take.particlesFrom(fromExclusive, toInclusive)) {
                val options = particleOptions(particle.type, particle.payload) ?: continue
                level.addParticle(
                    options, particle.force,
                    transform.x(particle.x, particle.z), transform.y(particle.y), transform.z(particle.x, particle.z),
                    transform.vx(particle.dx, particle.dz), particle.dy, transform.vz(particle.dx, particle.dz),
                )
            }
        }
        if (options.blocks && transform.blockRotation != null) {
            for (event in take.levelEventsFrom(fromExclusive, toInclusive)) {
                val pos = transform.block(event.pos)
                try {
                    level.levelEvent(null, event.type, pos, event.data)
                } catch (e: Exception) {
                    Unit
                }
            }
            val breaks = take.blocks.breaks
            for (i in 0 until breaks.size) {
                val t = breaks.ticks[i]
                if (t <= fromExclusive || t > toInclusive) continue
                val pos = transform.block(breaks.positions[i])
                val breaker = PUPPET_BREAK_BASE - breaks.actors[i]
                level.destroyBlockProgress(breaker, pos, breaks.progress[i])
                if (breaks.progress[i] in 0..9) breakIds += breaker to pos else breakIds -= breaker to pos
            }
        }
    }

    private fun playSound(level: ClientLevel, sound: TakeSound) {
        val location = ResourceLocation.tryParse(sound.sound) ?: return
        val event = BuiltInRegistries.SOUND_EVENT.get(location) ?: SoundEvent.createVariableRangeEvent(location)
        val source = SoundSource.values().firstOrNull { it.getName() == sound.source } ?: SoundSource.NEUTRAL
        if (options.only >= 0 && sound.actor != options.only) return
        val volume = sound.volume * options.volume
        if (volume <= 0f) return
        val bound = if (sound.actor >= 0) puppets[sound.actor]?.entity else null
        if (bound != null) {
            Minecraft.getInstance().soundManager.play(EntityBoundSoundInstance(event, source, volume, sound.pitch, bound, sound.seed))
        } else {
            val transform = options.transform
            level.playLocalSound(transform.x(sound.x, sound.z), transform.y(sound.y), transform.z(sound.x, sound.z), event, source, volume, sound.pitch, false)
        }
    }

    private fun applyEnvironment(level: ClientLevel, take: TakeModel, tick: Int) {
        val environment = take.environment
        if (environment.size == 0) return
        if (!environmentSaved) {
            environmentSaved = true
            savedDayTime = level.dayTime
            savedRain = level.getRainLevel(1f)
            savedThunder = level.getThunderLevel(1f)
        }
        level.setDayTime(environment.dayTimeAt(tick, 0f))
        level.setRainLevel(environment.rainAt(tick))
        level.setThunderLevel(environment.thunderAt(tick))
    }

    private fun remove(puppet: Puppet) {
        val entity = puppet.entity
        puppetIds -= entity.id
        if (entity.isPassenger) entity.stopRiding()
        val currentLevel = level ?: return
        currentLevel.removeEntity(entity.id, Entity.RemovalReason.DISCARDED)
    }

    private fun removePuppets() {
        for (puppet in puppets.values) remove(puppet)
        puppets.clear()
    }

    private fun restoreBlocks() {
        val currentLevel = level ?: return
        if (currentLevel !== Minecraft.getInstance().level) return
        ReplayHooks.applying++
        try {
            for ((pos, state) in liveBlocks) currentLevel.setBlock(pos, state, 19)
            for ((breaker, pos) in breakIds) currentLevel.destroyBlockProgress(breaker, pos, -1)
        } finally {
            ReplayHooks.applying--
        }
        liveBlocks.clear()
        appliedBlocks.clear()
        breakIds.clear()
    }

    private fun restoreEnvironment() {
        if (!environmentSaved) return
        environmentSaved = false
        val currentLevel = level ?: return
        if (currentLevel !== Minecraft.getInstance().level) return
        currentLevel.setDayTime(savedDayTime)
        currentLevel.setRainLevel(savedRain)
        currentLevel.setThunderLevel(savedThunder)
    }

    private fun resetWorld() {
        removePuppets()
        restoreBlocks()
        lastTick = Int.MIN_VALUE
    }

    fun close() {
        if (closed) return
        closed = true
        registry -= this
        removePuppets()
        restoreBlocks()
        restoreEnvironment()
        level = null
    }

    private fun warnOnce(message: String) {
        if (warned.add("$id|$message")) EngineLog.channel("Replay").warn("{}: {}", id, message)
    }

    companion object {
        private const val PUPPET_BASE = -1_000_000
        private const val PUPPET_BREAK_BASE = -2_000_000
        private var nextId = PUPPET_BASE
        private val registry = ArrayList<TakePlayback>()
        private val puppetIds = HashSet<Int>()
        private val warned = HashSet<String>()
        private val particleTypes = HashMap<String, ParticleType<*>?>()

        private fun nextPuppetId(): Int {
            nextId--
            if (nextId < PUPPET_BASE - 900_000) nextId = PUPPET_BASE - 1
            return nextId
        }

        @JvmStatic
        fun isPuppet(entity: Entity): Boolean = entity.id <= PUPPET_BASE && entity.id in puppetIds

        @JvmStatic
        fun activeCount(): Int = registry.size

        @JvmStatic
        fun puppetCount(): Int = puppetIds.size

        fun all(): List<TakePlayback> = registry.toList()

        @JvmStatic
        fun tickStartAll() {
            for (playback in registry.toList()) playback.tickStart()
        }

        @JvmStatic
        fun tickEndAll() {
            for (playback in registry.toList()) playback.tickEnd()
        }

        @JvmStatic
        fun closeOwner(owner: String) {
            for (playback in registry.toList()) if (playback.owner == owner) playback.close()
        }

        @JvmStatic
        fun closeAll() {
            for (playback in registry.toList()) playback.close()
            puppetIds.clear()
        }

        fun hideLive(entity: Entity): Boolean {
            if (registry.isEmpty() || isPuppet(entity)) return false
            for (playback in registry) {
                if (!playback.options.hideLive || playback.puppets.isEmpty()) continue
                val take = playback.model ?: continue
                val transform = playback.options.transform
                val h = take.header
                val cx = transform.x(h.originX, h.originZ)
                val cz = transform.z(h.originX, h.originZ)
                val cy = transform.y(h.originY)
                if (entity.distanceToSqr(cx, cy, cz) <= h.radius * h.radius) return true
            }
            return false
        }

        @Suppress("UNCHECKED_CAST")
        private fun particleOptions(type: String, payload: ByteArray): ParticleOptions? {
            val particleType = particleTypes.getOrPut(type) {
                ResourceLocation.tryParse(type)?.let { BuiltInRegistries.PARTICLE_TYPE.get(it) }
            } ?: return null
            return try {
                val buffer = FriendlyByteBuf(Unpooled.wrappedBuffer(payload))
                val typed = particleType as ParticleType<ParticleOptions>
                typed.deserializer.fromNetwork(typed, buffer)
            } catch (e: Exception) {
                null
            }
        }
    }
}

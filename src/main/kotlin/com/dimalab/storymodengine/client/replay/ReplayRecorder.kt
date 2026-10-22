package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.model.locomotion.LocomotionClient
import com.dimalab.storymodengine.client.model.locomotion.MantleClient
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.replay.TakeActorBuilder
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeBuilder
import com.dimalab.storymodengine.common.replay.TakeEvents
import com.dimalab.storymodengine.common.replay.TakeLevelEvent
import com.dimalab.storymodengine.common.replay.TakeParticle
import com.dimalab.storymodengine.common.replay.TakeProfile
import com.dimalab.storymodengine.common.replay.TakeSound
import com.dimalab.storymodengine.common.replay.format.SmeReplay
import com.dimalab.storymodengine.mixin.client.replay.SynchedEntityDataAccessor
import com.mojang.blaze3d.platform.NativeImage
import io.netty.buffer.Unpooled
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.commands.arguments.blocks.BlockStateParser
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.state.BlockState
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

object ReplayRecorder {

    const val DEFAULT_RADIUS = 64.0
    const val MAX_TICKS = 20 * 60 * 30
    const val MAX_ACTORS = 1024
    const val NAMESPACE = "storymodengine"

    private class Tracked(val entity: Entity, val actor: TakeActorBuilder) {
        var lastSwinging = false
        var lastSwingTime = 0
        var lastHurtTime = 0
        var lastLocomotion = -1
        var lastMantle = 0
        val equipment = arrayOfNulls<ItemStack>(EquipmentSlot.values().size)
        val brokenData = HashSet<Int>()
    }

    @JvmStatic
    @Volatile
    var active = false
        private set

    private var builder: TakeBuilder? = null
    private var level: ClientLevel? = null
    private var tick = 0
    private var radius = DEFAULT_RADIUS
    private val tracked = HashMap<Int, Tracked>()
    private val buffer = FriendlyByteBuf(Unpooled.buffer(256))
    private var wantThumbnail = false
    private val saving = AtomicBoolean(false)

    val ticks: Int get() = tick
    val actorCount: Int get() = builder?.actorCount ?: 0
    val thumbnailPending: Boolean get() = wantThumbnail

    fun start(requestedRadius: Double = DEFAULT_RADIUS, name: String? = null): String? {
        val minecraft = Minecraft.getInstance()
        val currentLevel = minecraft.level ?: return "Нет мира для записи"
        val player = minecraft.player ?: return "Нет игрока для записи"
        if (active) return "Запись уже идёт"
        if (saving.get()) return "Предыдущая запись ещё сохраняется"
        if (TakePlayback.activeCount() > 0) return "Остановите воспроизведение дубля перед записью"
        radius = requestedRadius.coerceIn(8.0, 256.0)
        val mods = net.minecraftforge.fml.ModList.get().mods.map { "${it.modId}@${it.version}" }
        builder = TakeBuilder(
            name?.takeIf { it.isNotBlank() }?.let { sanitize(it) } ?: defaultName(), currentLevel.dimension().location().toString(),
            player.x, player.y, player.z, player.yRot, radius, player.gameProfile.name, mods,
        )
        level = currentLevel
        tick = 0
        tracked.clear()
        ReplayHooks.reset()
        wantThumbnail = true
        active = true
        EngineLog.channel("Replay").info("Запись дубля начата: радиус {} блоков", radius)
        return null
    }

    fun stop(name: String? = null, save: Boolean = true): String {
        val current = builder ?: return "Запись не идёт"
        active = false
        builder = null
        level = null
        for (entry in tracked.values) if (entry.actor.endTick < 0) entry.actor.endTick = tick
        tracked.clear()
        wantThumbnail = false
        if (!save || tick == 0) return "Запись отменена"
        val fileName = sanitize(name?.takeIf { it.isNotBlank() } ?: current.name)
        val take = current.build(tick)
        val id = ResourceLocation(NAMESPACE, "${SmeReplay.FOLDER}/$fileName.${SmeReplay.EXTENSION}")
        val duration = tick
        saving.set(true)
        val thread = Thread({
            try {
                val bytes = SmeReplay.encode(take)
                ProjectPack.write(id, bytes)
                Minecraft.getInstance().execute {
                    AssetIndex.invalidate()
                    TakeLibrary.invalidate(id)
                    notify("Дубль сохранён: $id (${format(duration)}, актёров ${take.actors.size}, ${bytes.size / 1024} КБ)")
                    ReplayRecordFlow.saved(id)
                }
                EngineLog.channel("Replay").info("Дубль {} сохранён: {} тиков, {} актёров, {} байт", id, duration, take.actors.size, bytes.size)
            } catch (e: Exception) {
                EngineLog.channel("Replay").error("Не удалось сохранить дубль $id", e)
                Minecraft.getInstance().execute { notify("Не удалось сохранить дубль: ${e.message}") }
            } finally {
                saving.set(false)
            }
        }, "SME Replay Save")
        thread.isDaemon = true
        thread.start()
        return "Сохраняю дубль $fileName (${format(duration)})…"
    }

    fun toggle(): String = if (active) stop() else start()?.let { "Не удалось начать запись: $it" } ?: "Запись дубля начата"

    fun tick() {
        val current = builder ?: return
        val minecraft = Minecraft.getInstance()
        val currentLevel = minecraft.level
        val player = minecraft.player
        if (currentLevel == null || player == null || currentLevel !== level) {
            notify(stop())
            return
        }
        if (minecraft.isPaused) return
        val radiusSq = radius * radius
        val seen = HashSet<Int>()
        for (entity in currentLevel.entitiesForRendering()) {
            if (TakePlayback.isPuppet(entity)) continue
            if (entity !== player && entity.distanceToSqr(player) > radiusSq) continue
            if (entity.isRemoved) continue
            var entry = tracked[entity.id]
            if (entry != null && entry.entity !== entity) {
                finish(entry)
                entry = null
            }
            if (entry == null) {
                if (current.actorCount >= MAX_ACTORS) continue
                entry = register(current, entity)
                tracked[entity.id] = entry
            }
            seen += entity.id
            capture(entry)
        }
        val iterator = tracked.entries.iterator()
        while (iterator.hasNext()) {
            val (id, entry) = iterator.next()
            if (id !in seen) {
                finish(entry)
                iterator.remove()
            } else {
                val vehicle = entry.entity.vehicle
                entry.actor.vehicle(tick, vehicle?.let { tracked[it.id]?.actor?.id } ?: -1)
            }
        }
        if (tick % 20 == 0) {
            current.environment(tick, currentLevel.dayTime, currentLevel.getRainLevel(1f), currentLevel.getThunderLevel(1f))
        }
        tick++
        if (tick >= MAX_TICKS) notify(stop())
    }

    fun captureThumbnail() {
        if (!wantThumbnail || !active) return
        wantThumbnail = false
        val minecraft = Minecraft.getInstance()
        try {
            Screenshot.takeScreenshot(minecraft.mainRenderTarget).use { full ->
                val width = 320
                val height = 180
                var w = full.width
                var h = full.height
                if (w * height > h * width) w = h * width / height else h = w * height / width
                NativeImage(width, height, false).use { out ->
                    full.resizeSubRectTo((full.width - w) / 2, (full.height - h) / 2, w, h, out)
                    builder?.thumbnail = out.asByteArray()
                }
            }
        } catch (e: Exception) {
            EngineLog.channel("Replay").warn("Не удалось снять превью дубля: {}", e.toString())
        }
    }

    private fun register(current: TakeBuilder, entity: Entity): Tracked {
        val type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.type).toString()
        val profile = (entity as? Player)?.let { profileOf(it) }
        val nbt = try {
            val tag = CompoundTag()
            entity.saveWithoutId(tag)
            tag.remove("UUID")
            tag.remove("Pos")
            tag.remove("Motion")
            tag.remove("Passengers")
            tag.toString()
        } catch (e: Exception) {
            "{}"
        }
        val name = if (entity is Player) null else entity.customName?.string
        val kind = if (entity is Player) TakeActorKind.PLAYER else TakeActorKind.ENTITY
        return Tracked(entity, current.actor(type, kind, name, profile, nbt, tick))
    }

    private fun profileOf(player: Player): TakeProfile {
        val profile = (player as? AbstractClientPlayer)?.let { client ->
            Minecraft.getInstance().connection?.getPlayerInfo(client.uuid)?.profile
        } ?: player.gameProfile
        var textures = profile.properties.get("textures").firstOrNull()
        val minecraft = Minecraft.getInstance()
        if ((textures == null || !textures.hasSignature()) && player.uuid == minecraft.user.profileId) {
            minecraft.profileProperties.get("textures").firstOrNull()?.let { textures = it }
        }
        return TakeProfile(profile.id?.toString() ?: player.uuid.toString(), profile.name ?: player.scoreboardName, textures?.value, textures?.signature)
    }

    private fun capture(entry: Tracked) {
        val entity = entry.entity
        val actor = entry.actor
        val living = entity as? LivingEntity
        actor.frame(entity.x, entity.y, entity.z, entity.yRot, entity.xRot, entity.yHeadRot, living?.yBodyRot ?: entity.yRot)
        val items = (entity.entityData as SynchedEntityDataAccessor).`sme$items`()
        for (item in items.values) {
            val id = item.accessor.id
            if (id in entry.brokenData) continue
            try {
                buffer.clear()
                item.value().write(buffer)
                val bytes = ByteArray(buffer.readableBytes())
                buffer.getBytes(0, bytes)
                actor.data(tick, id, bytes)
            } catch (e: Exception) {
                entry.brokenData += id
            }
        }
        if (living != null) {
            for (slot in EquipmentSlot.values()) {
                val stack = living.getItemBySlot(slot)
                val last = entry.equipment[slot.ordinal]
                if (last != null && ItemStack.matches(last, stack)) continue
                if (last == null && stack.isEmpty) {
                    entry.equipment[slot.ordinal] = ItemStack.EMPTY
                    continue
                }
                entry.equipment[slot.ordinal] = stack.copy()
                actor.equipment(tick, slot.ordinal, if (stack.isEmpty) "" else stack.save(CompoundTag()).toString())
            }
            val swinging = living.swinging
            if (swinging && (!entry.lastSwinging || living.swingTime < entry.lastSwingTime)) {
                actor.event(tick, TakeEvents.SWING, living.swingingArm?.ordinal ?: 0)
            }
            entry.lastSwinging = swinging
            entry.lastSwingTime = living.swingTime
            if (living.hurtTime > entry.lastHurtTime) {
                actor.event(tick, TakeEvents.HURT, Math.round(living.hurtDir * 10f))
            }
            entry.lastHurtTime = living.hurtTime
            val locomotion = LocomotionClient.gait(living, 0f) or (LocomotionClient.selectedMode(living) shl 4)
            if (locomotion != entry.lastLocomotion) {
                actor.event(tick, TakeEvents.LOCOMOTION, locomotion)
                entry.lastLocomotion = locomotion
            }
            val mantle = MantleClient.move(living.id)
            if (mantle != null && mantle.serial != entry.lastMantle) {
                actor.event(tick, TakeEvents.MANTLE, mantle.type or (mantle.ticks shl 4))
                entry.lastMantle = mantle.serial
            }
        }
    }

    private fun finish(entry: Tracked) {
        if (entry.actor.endTick >= 0) return
        entry.actor.endTick = tick
        entry.actor.died = (entry.entity as? LivingEntity)?.isDeadOrDying == true
    }

    private fun inRange(x: Double, y: Double, z: Double): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        return player.distanceToSqr(x, y, z) <= radius * radius
    }

    fun recordSound(sound: String, source: SoundSource, actor: Int, x: Double, y: Double, z: Double, volume: Float, pitch: Float, seed: Long) {
        val current = builder ?: return
        if (source == SoundSource.MUSIC || !inRange(x, y, z)) return
        current.sound(TakeSound(tick, sound, source.getName(), actor, x, y, z, volume, pitch, seed))
    }

    fun recordEntitySound(entity: Entity, sound: String, source: SoundSource, volume: Float, pitch: Float, seed: Long) {
        val actor = tracked[entity.id]?.takeIf { it.entity === entity }?.actor?.id ?: -1
        recordSound(sound, source, actor, entity.x, entity.y, entity.z, volume, pitch, seed)
    }

    fun recordParticle(options: ParticleOptions, force: Boolean, x: Double, y: Double, z: Double, dx: Double, dy: Double, dz: Double) {
        val current = builder ?: return
        if (!inRange(x, y, z)) return
        val type = BuiltInRegistries.PARTICLE_TYPE.getKey(options.type) ?: return
        val payload = try {
            buffer.clear()
            options.writeToNetwork(buffer)
            ByteArray(buffer.readableBytes()).also { buffer.getBytes(0, it) }
        } catch (e: Exception) {
            return
        }
        current.particle(TakeParticle(tick, type.toString(), payload, force, x, y, z, dx, dy, dz))
    }

    fun recordLevelEvent(type: Int, pos: BlockPos, data: Int) {
        val current = builder ?: return
        if (!inRange(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)) return
        current.levelEvent(TakeLevelEvent(tick, type, pos.asLong(), data))
    }

    fun recordBreak(breaker: Int, pos: BlockPos, progress: Int) {
        val current = builder ?: return
        if (!inRange(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)) return
        val actor = tracked[breaker]?.actor?.id ?: -1
        current.breakProgress(tick, actor, pos.asLong(), progress)
    }

    fun recordBlock(level: ClientLevel, pos: BlockPos, state: BlockState) {
        val current = builder ?: return
        if (level !== this.level || !inRange(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)) return
        val old = level.getBlockState(pos)
        if (old == state) return
        current.block(tick, pos.asLong(), BlockStateParser.serialize(old), BlockStateParser.serialize(state))
    }

    fun recordEntityEvent(entity: Entity, event: Int) {
        val entry = tracked[entity.id]?.takeIf { it.entity === entity } ?: return
        entry.actor.event(tick, TakeEvents.ENTITY_EVENT, event)
    }

    fun recordAnimate(entity: Entity, action: Int) {
        val entry = tracked[entity.id]?.takeIf { it.entity === entity } ?: return
        entry.actor.event(tick, TakeEvents.ANIMATE, action)
    }

    fun clear() {
        if (active) {
            val message = stop(save = true)
            EngineLog.channel("Replay").info("Выход из мира во время записи: {}", message)
        }
    }

    private fun defaultName(): String = "take_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))

    fun sanitize(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9_./-]"), "_").trim('_', '.', '/').ifEmpty { defaultName() }

    fun format(ticks: Int): String {
        val seconds = ticks / 20
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun notify(message: String) {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(message), false)
    }
}

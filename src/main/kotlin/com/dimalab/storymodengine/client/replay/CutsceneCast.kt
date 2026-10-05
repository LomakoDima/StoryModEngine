package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneFrame
import com.dimalab.storymodengine.common.cinematic.curve.CastActor
import com.dimalab.storymodengine.common.cinematic.curve.CastSource
import com.dimalab.storymodengine.common.cinematic.curve.CastTrack
import com.dimalab.storymodengine.common.entity.npc.NpcEntity
import com.dimalab.storymodengine.common.replay.TakeActor
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeBlocks
import com.dimalab.storymodengine.common.replay.TakeChannel
import com.dimalab.storymodengine.common.replay.TakeEnvironment
import com.dimalab.storymodengine.common.replay.TakeEvents
import com.dimalab.storymodengine.common.replay.TakeHeader
import com.dimalab.storymodengine.common.replay.TakeModel
import com.dimalab.storymodengine.common.replay.TakeProfile
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import kotlin.math.cos
import kotlin.math.sin

object CutsceneCast {

    const val OWNER = "cast"
    private const val ALWAYS = Int.MAX_VALUE / 4

    private class Active(
        var actor: CastActor,
        val playback: TakePlayback,
        val signature: String,
    ) {
        var frame: CutsceneFrame? = null
    }

    private val active = LinkedHashMap<String, Active>()
    private val scratch = FloatArray(6)

    @JvmStatic
    fun apply(track: CastTrack?, tick: Int, playing: Boolean, frame: CutsceneFrame?) {
        if (track == null || track.isEmpty) {
            clear()
            return
        }
        val wanted = LinkedHashMap<String, CastActor>()
        for ((index, actor) in track.actors.withIndex()) {
            if (actor.alive(tick)) wanted["$index:${actor.name}"] = actor
        }
        val iterator = active.entries.iterator()
        while (iterator.hasNext()) {
            val (key, state) = iterator.next()
            if (key !in wanted || state.playback.closed) {
                state.playback.close()
                iterator.remove()
            }
        }
        for ((key, actor) in wanted) {
            val signature = signature(actor)
            var state = active[key]
            if (state != null && state.signature != signature) {
                state.playback.close()
                active.remove(key)
                state = null
            }
            if (state == null) {
                state = create(actor, signature) ?: continue
                active[key] = state
            }
            state.actor = actor
            state.frame = frame
            val link = actor.link
            val target = if (playing) tick + 1 else tick
            state.playback.request(if (link != null) link.takeTick(target) else target, playing)
        }
    }

    private fun signature(actor: CastActor): String {
        val source = actor.source
        val link = actor.link
        return listOf(
            source.kind, source.entity, source.nbt, source.profile?.name, source.profile?.textures,
            source.npcModel, source.npcSkin, source.npcAnimation, link?.take, link?.actor,
        ).joinToString("|")
    }

    private fun create(actor: CastActor, signature: String): Active? {
        val link = actor.link
        val playback = if (link != null) {
            val id = TakeLibrary.parse(link.take) ?: return null
            TakePlayback(
                id, OWNER,
                TakeOptions(only = link.actor, blocks = false, sounds = true, particles = false, environment = false, hideLive = false),
            )
        } else {
            TakePlayback(
                ResourceLocation("storymodengine", "cast/" + actor.name.lowercase().replace(Regex("[^a-z0-9_]"), "_")),
                OWNER,
                TakeOptions(only = 1, blocks = false, sounds = false, particles = false, environment = false, hideLive = false),
                synthetic(actor.source),
            )
        }
        val state = Active(actor, playback, signature)
        playback.poseOverride = { takeActor, takeTick -> pose(state, takeActor, takeTick) }
        playback.onSpawn = { _, entity -> configure(state.actor.source, entity) }
        return state
    }

    private fun pose(state: Active, takeActor: TakeActor, takeTick: Int): PuppetPose? {
        val actor = state.actor
        if (actor.x.isEmpty && actor.y.isEmpty && actor.z.isEmpty) return null
        val link = actor.link
        val tick = if (link != null) link.cutsceneTick(takeTick) else takeTick
        actor.pose(tick / CastActor.TICKS_PER_SECOND, scratch)
        val frame = state.frame ?: CutsceneFrame.IDENTITY
        val radians = Math.toRadians(frame.yaw().toDouble())
        val c = cos(radians)
        val s = sin(radians)
        val lx = scratch[0].toDouble()
        val lz = scratch[2].toDouble()
        val x = frame.x() + lx * c - lz * s
        val y = frame.y() + scratch[1].toDouble()
        val z = frame.z() + lx * s + lz * c
        val yaw = scratch[3] + frame.yaw()
        val head = scratch[5] + frame.yaw()
        val body = if (link != null && takeActor.frames > 0) {
            takeActor.bodyYaw(takeTick) - takeActor.yaw(takeTick) + yaw
        } else {
            yaw
        }
        return PuppetPose(x, y, z, yaw, scratch[4], head, body)
    }

    private fun configure(source: CastSource, entity: net.minecraft.world.entity.Entity) {
        if (entity !is NpcEntity) return
        source.npcModel?.takeIf { it.isNotBlank() }?.let { entity.setModelName(it) }
        source.npcSkin?.takeIf { it.isNotBlank() }?.let { entity.setSkinOwner(it) }
        source.npcAnimation?.takeIf { it.isNotBlank() }?.let { entity.setAnimation(it) }
    }

    private fun synthetic(source: CastSource): TakeModel {
        val profile = if (source.kind == CastSource.PLAYER) source.profile ?: localProfile() else null
        val actor = TakeActor(
            1, source.entity,
            if (source.kind == CastSource.PLAYER) TakeActorKind.PLAYER else TakeActorKind.ENTITY,
            null, profile, source.nbt, 0, ALWAYS, false,
            DoubleArray(3), FloatArray(4), emptyMap(), emptyMap(), TakeChannel(IntArray(0), emptyList()), TakeEvents.EMPTY,
        )
        val header = TakeHeader("cast", "", 0.0, 0.0, 0.0, 0f, 0.0, ALWAYS, 0L, "", emptyList())
        return TakeModel(header, listOf(actor), TakeBlocks.EMPTY, emptyList(), emptyList(), emptyList(), TakeEnvironment.EMPTY, null)
    }

    fun localProfile(): TakeProfile? {
        val player = Minecraft.getInstance().player ?: return null
        val profile = Minecraft.getInstance().connection?.getPlayerInfo(player.uuid)?.profile ?: player.gameProfile
        val textures = profile.properties.get("textures").firstOrNull()
        return TakeProfile(player.uuid.toString(), profile.name ?: player.scoreboardName, textures?.value, textures?.signature)
    }

    @JvmStatic
    fun ready(): Boolean = active.values.all { it.playback.ready || it.playback.failure != null }

    @JvmStatic
    fun clear() {
        active.values.forEach { it.playback.close() }
        active.clear()
    }
}

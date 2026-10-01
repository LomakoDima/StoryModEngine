package com.dimalab.storymodengine.client.video

import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundSource

object ActorVideo {

    private const val OWNER = "actor"
    private const val RELEASE_MARGIN = 1.25
    private const val DRIFT_LIMIT = 0.5

    private class State(val actor: SmeActorEntity, val source: VideoSource, val player: VideoPlayer) {
        var lastSync = 0L
    }

    private val states = HashMap<Int, State>()

    @JvmStatic
    fun tick(actor: SmeActorEntity) {
        val props = actor.props()
        val source = VideoSource.parse(props.getString("video"))
        val range = props.getDouble("range")
        val distance = distanceTo(actor)
        val existing = states[actor.id]
        if (existing != null && (existing.actor !== actor || existing.source != source || distance > range * RELEASE_MARGIN)) {
            existing.player.close()
            states.remove(actor.id)
        }
        if (source == null || distance > range) return
        val state = states[actor.id] ?: State(actor, source, VideoPlayers.create(
            source,
            VideoOptions(owner = OWNER, positional = true, category = SoundSource.RECORDS, loop = props.getBoolean("loop")),
        )).also { states[actor.id] = it }
        val player = state.player
        player.loop = props.getBoolean("loop")
        player.volume = props.getDouble("volume").toFloat()
        val height = screenHeight(actor, player)
        player.setWorldPosition(actor.x, actor.y + height / 2.0, actor.z, range.toFloat())
        sync(actor, state, props.getString("state"))
    }

    private fun sync(actor: SmeActorEntity, state: State, mode: String) {
        val player = state.player
        if (player.info == null) return
        val props = actor.props()
        when (mode) {
            "stopped" -> {
                if (player.playing || player.position() > 0.05) player.stop()
            }
            "paused" -> {
                val target = expected(actor, player, props.getDouble("pausedAt"))
                if (player.playing) player.pause()
                if (kotlin.math.abs(player.position() - target) > 0.05) player.seek(target)
            }
            else -> {
                val started = props.getDouble("startedAt")
                if (started > 0.0) {
                    val level = actor.level()
                    val now = level.gameTime + Minecraft.getInstance().frameTime
                    val target = expected(actor, player, (now - started) / 20.0)
                    val time = System.nanoTime()
                    if (kotlin.math.abs(player.position() - target) > DRIFT_LIMIT && time - state.lastSync > 1_000_000_000L) {
                        state.lastSync = time
                        player.seek(target)
                    }
                }
                if (!player.playing && player.state != VideoPlayer.State.ENDED) player.play()
            }
        }
    }

    private fun expected(actor: SmeActorEntity, player: VideoPlayer, seconds: Double): Double {
        val duration = player.duration
        if (duration <= 0.0) return 0.0
        return if (actor.props().getBoolean("loop")) ((seconds % duration) + duration) % duration else seconds.coerceIn(0.0, duration)
    }

    @JvmStatic
    fun screenHeight(actor: SmeActorEntity, player: VideoPlayer?): Double {
        val props = actor.props()
        val height = props.getDouble("height")
        if (height > 0.0) return height
        val aspect = player?.takeIf { it.info != null }?.aspect ?: (16f / 9f)
        return props.getDouble("width") / aspect
    }

    @JvmStatic
    fun playerOf(actor: SmeActorEntity): VideoPlayer? = states[actor.id]?.takeIf { it.actor === actor }?.player

    @JvmStatic
    fun texture(actor: SmeActorEntity): ResourceLocation? = playerOf(actor)?.takeIf { it.texture.ready }?.location

    @JvmStatic
    fun sweep() {
        val level = Minecraft.getInstance().level
        val iterator = states.entries.iterator()
        while (iterator.hasNext()) {
            val (id, state) = iterator.next()
            val alive = level != null && state.actor.isAlive && level.getEntity(id) === state.actor && state.actor.kind() == ActorKind.VIDEO
            if (!alive) {
                state.player.close()
                iterator.remove()
            }
        }
    }

    @JvmStatic
    fun clear() {
        states.values.forEach { it.player.close() }
        states.clear()
    }

    private fun distanceTo(actor: SmeActorEntity): Double {
        val camera = Minecraft.getInstance().gameRenderer.mainCamera
        val eye = if (camera.isInitialized) camera.position else Minecraft.getInstance().player?.eyePosition ?: return Double.MAX_VALUE
        return Math.sqrt(actor.position().distanceToSqr(eye))
    }
}

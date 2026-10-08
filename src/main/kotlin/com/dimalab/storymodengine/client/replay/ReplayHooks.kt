package com.dimalab.storymodengine.client.replay

import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.network.protocol.game.ClientboundAnimatePacket
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState

object ReplayHooks {

    private var entityTickDepth = 0
    private var levelEventDepth = 0

    @JvmStatic
    var applying = 0

    private fun recording(): Boolean = ReplayRecorder.active && applying == 0

    @JvmStatic
    fun sound(x: Double, y: Double, z: Double, sound: SoundEvent, source: SoundSource, volume: Float, pitch: Float, seed: Long) {
        if (!recording() || levelEventDepth > 0) return
        ReplayRecorder.recordSound(sound.location.toString(), source, -1, x, y, z, volume, pitch, seed)
    }

    @JvmStatic
    fun entitySound(player: Player?, entity: Entity, sound: Holder<SoundEvent>, source: SoundSource, volume: Float, pitch: Float, seed: Long) {
        if (!recording() || levelEventDepth > 0 || player !== Minecraft.getInstance().player) return
        ReplayRecorder.recordEntitySound(entity, sound.value().location.toString(), source, volume, pitch, seed)
    }

    @JvmStatic
    fun particle(options: ParticleOptions, force: Boolean, x: Double, y: Double, z: Double, dx: Double, dy: Double, dz: Double) {
        if (!recording() || entityTickDepth > 0 || levelEventDepth > 0) return
        ReplayRecorder.recordParticle(options, force, x, y, z, dx, dy, dz)
    }

    @JvmStatic
    fun levelEventStart(type: Int, pos: BlockPos, data: Int) {
        if (recording() && levelEventDepth == 0) ReplayRecorder.recordLevelEvent(type, pos, data)
        levelEventDepth++
    }

    @JvmStatic
    fun levelEventEnd() {
        if (levelEventDepth > 0) levelEventDepth--
    }

    @JvmStatic
    fun entityTickStart() {
        entityTickDepth++
    }

    @JvmStatic
    fun entityTickEnd() {
        if (entityTickDepth > 0) entityTickDepth--
    }

    @JvmStatic
    fun breakProgress(breaker: Int, pos: BlockPos, progress: Int) {
        com.dimalab.storymodengine.client.playermodel.VanillaPoseState.noteBreak(breaker, progress)
        if (recording()) ReplayRecorder.recordBreak(breaker, pos, progress)
    }

    @JvmStatic
    fun block(level: Level, pos: BlockPos, state: BlockState) {
        if (!recording() || level !is ClientLevel) return
        ReplayRecorder.recordBlock(level, pos, state)
    }

    @JvmStatic
    fun entityEvent(packet: ClientboundEntityEventPacket) {
        if (!recording()) return
        val level = Minecraft.getInstance().level ?: return
        val entity = packet.getEntity(level) ?: return
        ReplayRecorder.recordEntityEvent(entity, packet.eventId.toInt())
    }

    @JvmStatic
    fun animate(packet: ClientboundAnimatePacket) {
        if (!recording()) return
        val action = packet.action
        if (action != ClientboundAnimatePacket.CRITICAL_HIT && action != ClientboundAnimatePacket.MAGIC_CRITICAL_HIT) return
        val level = Minecraft.getInstance().level ?: return
        val entity = level.getEntity(packet.id) ?: return
        ReplayRecorder.recordAnimate(entity, action)
    }

    fun reset() {
        entityTickDepth = 0
        levelEventDepth = 0
    }
}

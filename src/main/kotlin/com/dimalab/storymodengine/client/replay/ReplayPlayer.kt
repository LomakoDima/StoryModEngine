package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.common.replay.TakeProfile
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.multiplayer.PlayerInfo
import net.minecraft.client.player.RemotePlayer
import java.util.UUID

class ReplayPlayer(level: ClientLevel, profile: GameProfile, private val originalId: UUID?) : RemotePlayer(level, profile) {

    private val info: PlayerInfo? = if (profile.properties.containsKey("textures")) PlayerInfo(profile, false) else null

    override fun getPlayerInfo(): PlayerInfo? {
        if (info != null) return info
        val id = originalId ?: return null
        return Minecraft.getInstance().connection?.getPlayerInfo(id)
    }

    override fun isSpectator(): Boolean = false

    override fun isCreative(): Boolean = false

    companion object {
        fun create(level: ClientLevel, profile: TakeProfile?): ReplayPlayer {
            val name = profile?.name?.takeIf { it.isNotBlank() } ?: "Player"
            val game = GameProfile(UUID.randomUUID(), name)
            val textures = profile?.textures
            if (textures != null) game.properties.put("textures", Property("textures", textures, profile.signature))
            val original = profile?.id?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            return ReplayPlayer(level, game, original)
        }
    }
}

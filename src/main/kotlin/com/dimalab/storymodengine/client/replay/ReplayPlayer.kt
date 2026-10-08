package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.common.replay.TakeProfile
import com.mojang.authlib.GameProfile
import com.mojang.authlib.minecraft.MinecraftProfileTexture
import com.mojang.authlib.properties.Property
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.multiplayer.PlayerInfo
import net.minecraft.client.player.RemotePlayer
import net.minecraft.client.resources.DefaultPlayerSkin
import net.minecraft.resources.ResourceLocation
import java.util.UUID

class ReplayPlayer(
    level: ClientLevel,
    profile: GameProfile,
    private val originalId: UUID?,
    private val skinProfile: GameProfile?,
) : RemotePlayer(level, profile) {

    @Volatile
    private var skin: ResourceLocation? = null

    @Volatile
    private var cape: ResourceLocation? = null

    @Volatile
    private var model: String? = null

    private var requested = false

    private fun live(): PlayerInfo? {
        val id = originalId ?: return null
        return Minecraft.getInstance().connection?.getPlayerInfo(id)
    }

    private fun request() {
        if (requested) return
        requested = true
        val source = skinProfile ?: return
        Minecraft.getInstance().skinManager.registerSkins(source, { type, location, texture ->
            when (type) {
                MinecraftProfileTexture.Type.SKIN -> {
                    model = texture.getMetadata("model") ?: "default"
                    skin = location
                }
                MinecraftProfileTexture.Type.CAPE -> cape = location
                else -> Unit
            }
        }, false)
    }

    private val fallbackId: UUID get() = originalId ?: uuid

    override fun getPlayerInfo(): PlayerInfo? = live()

    override fun isSkinLoaded(): Boolean = live()?.isSkinLoaded ?: (skin != null)

    override fun getSkinTextureLocation(): ResourceLocation {
        live()?.let { return it.skinLocation }
        request()
        return skin ?: DefaultPlayerSkin.getDefaultSkin(fallbackId)
    }

    override fun getModelName(): String {
        live()?.let { return it.modelName }
        request()
        return model ?: DefaultPlayerSkin.getSkinModelName(fallbackId)
    }

    override fun isCapeLoaded(): Boolean = live() != null || cape != null

    override fun getCloakTextureLocation(): ResourceLocation? {
        live()?.let { return it.capeLocation }
        request()
        return cape
    }

    override fun isElytraLoaded(): Boolean = isCapeLoaded()

    override fun getElytraTextureLocation(): ResourceLocation? {
        live()?.let { return it.elytraLocation }
        request()
        return cape
    }

    override fun isSpectator(): Boolean = false

    override fun isCreative(): Boolean = false

    companion object {
        fun create(level: ClientLevel, profile: TakeProfile?): ReplayPlayer {
            val name = profile?.name?.takeIf { it.isNotBlank() } ?: "Player"
            val original = profile?.id?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            val textures = profile?.textures
            val skinProfile = if (textures != null) {
                GameProfile(original ?: UUID.randomUUID(), name).also {
                    it.properties.put("textures", Property("textures", textures, profile.signature))
                }
            } else {
                null
            }
            return ReplayPlayer(level, GameProfile(UUID.randomUUID(), name), original, skinProfile)
        }
    }
}

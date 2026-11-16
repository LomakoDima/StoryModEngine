package com.dimalab.storymodengine.common.runtime

import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation

interface SmeLiveOwner {
    val liveTitle: String
    fun restoreFromDisk()
    fun pullFromDisk()
}

object SmeLiveSession {

    private val claims = HashMap<ResourceLocation, SmeLiveOwner>()

    fun claim(id: ResourceLocation, owner: SmeLiveOwner) {
        claims[id] = owner
    }

    fun release(id: ResourceLocation) {
        claims.remove(id)
    }

    fun owned(id: ResourceLocation): Boolean = claims.containsKey(id)

    fun owner(id: ResourceLocation): SmeLiveOwner? = claims[id]

    fun restore(id: ResourceLocation) {
        val owner = claims.remove(id) ?: return
        try {
            owner.restoreFromDisk()
            EngineLog.channel("Runtime").info("Live edits {} reverted to file", id)
        } catch (e: Exception) {
            EngineLog.channel("Runtime").error("Could not revert live edits $id", e)
        }
    }

    fun restoreAll() {
        for (id in claims.keys.toList()) restore(id)
    }
}

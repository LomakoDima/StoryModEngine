package com.dimalab.storymodengine.client.vfx.format

import net.minecraft.resources.ResourceLocation

object VfxEmbeddedTextures {

    private val images = LinkedHashMap<ResourceLocation, ByteArray>()

    fun clear() {
        images.clear()
    }

    fun put(entries: Map<String, ByteArray>) {
        for ((name, bytes) in entries) {
            val id = ResourceLocation.tryParse(name) ?: continue
            images[id] = bytes
        }
    }

    fun get(texture: ResourceLocation): ByteArray? = images[texture]

    fun ids(): Set<ResourceLocation> = images.keys
}

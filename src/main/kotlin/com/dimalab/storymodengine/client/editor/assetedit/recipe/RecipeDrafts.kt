package com.dimalab.storymodengine.client.editor.assetedit.recipe

import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation

object RecipeDrafts {

    private val drafts = HashMap<ResourceLocation, JsonObject>()

    fun put(id: ResourceLocation, json: JsonObject) {
        drafts[id] = json.deepCopy()
    }

    fun get(id: ResourceLocation): JsonObject? = drafts[id]?.deepCopy()

    fun contains(id: ResourceLocation): Boolean = id in drafts

    fun remove(id: ResourceLocation) {
        drafts.remove(id)
    }

    fun clear() {
        drafts.clear()
    }
}

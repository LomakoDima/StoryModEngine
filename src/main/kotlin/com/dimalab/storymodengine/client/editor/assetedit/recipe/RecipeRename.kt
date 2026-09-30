package com.dimalab.storymodengine.client.editor.assetedit.recipe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.minecraft.resources.ResourceLocation

object RecipeRename {

    var target by mutableStateOf<ResourceLocation?>(null)
        private set
    var name by mutableStateOf("")
    var deleting by mutableStateOf<ResourceLocation?>(null)
        private set

    fun open(id: ResourceLocation) {
        target = id
        name = id.path.removePrefix("recipes/").removeSuffix(".json")
    }

    fun dismiss() {
        target = null
    }

    fun apply() {
        val id = target ?: return
        target = null
        RecipeCatalog.rename(id, name)
    }

    fun confirmDelete(id: ResourceLocation) {
        deleting = id
    }

    fun dismissDelete() {
        deleting = null
    }

    fun applyDelete() {
        val id = deleting ?: return
        deleting = null
        RecipeCatalog.delete(id)
    }
}

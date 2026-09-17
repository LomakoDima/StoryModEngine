package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.entity.ModEntities
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.resources.ResourceLocation

object ModelPreviews {

    const val DIRECTORY = "storymodengine/models"

    private val previews = HashMap<String, ModelEntity>()
    private var previewLevel: ClientLevel? = null
    private var names: List<String>? = null

    fun create(model: String): ModelEntity? {
        val level = Minecraft.getInstance().level ?: return null
        val entity = ModEntities.MODEL.get().create(level) ?: return null
        entity.setModelName(model)
        return entity
    }

    fun get(model: String): ModelEntity? {
        val level = Minecraft.getInstance().level ?: return null
        if (level !== previewLevel) {
            previews.clear()
            previewLevel = level
        }
        return previews.getOrPut(model) { create(model) ?: return null }
    }

    fun modelName(id: ResourceLocation): String? {
        if (id.namespace != StoryModEngine.MODID || !id.path.startsWith("$DIRECTORY/")) return null
        val file = id.path.removePrefix("$DIRECTORY/")
        return when {
            file.endsWith(".gltf") -> file.removeSuffix(".gltf")
            file.endsWith(".glb") -> file.removeSuffix(".glb")
            else -> null
        }
    }

    fun names(): List<String> {
        names?.let { return it }
        val found = try {
            Minecraft.getInstance().resourceManager
                .listResources(DIRECTORY) { it.path.endsWith(".gltf") || it.path.endsWith(".glb") }
                .keys.mapNotNull { modelName(it) }
        } catch (e: Exception) {
            emptyList()
        }
        val sorted = found.distinct().sorted()
        names = sorted
        return sorted
    }

    fun invalidate() {
        previews.clear()
        names = null
    }
}

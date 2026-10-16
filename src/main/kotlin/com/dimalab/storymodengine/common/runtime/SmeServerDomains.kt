package com.dimalab.storymodengine.common.runtime

import com.dimalab.storymodengine.common.cinematic.json.CutsceneJsonLoader
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry
import com.dimalab.storymodengine.common.dialogue.json.DialogueJsonLoader
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.quest.json.QuestJsonLoader
import com.dimalab.storymodengine.common.quest.QuestRegistry
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.packs.PackType
import net.minecraft.world.item.crafting.Recipe
import net.minecraft.world.item.crafting.RecipeManager

object SmeServerRuntime {

    var server: MinecraftServer? = null

    private var discovered = false

    fun install(instance: MinecraftServer) {
        server = instance
        if (!discovered) {
            discovered = true
            val count = SmeDomainDiscovery.run(false)
            EngineLog.channel("Runtime").info("Серверных доменов: {}", count)
        }
    }

    fun shutdown() {
        server = null
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
object RecipeDomain : SmeReloadDomain {

    override val id = "recipe"
    override val title = "Рецепты"
    override val side = SmeSide.SERVER

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.SERVER_DATA && change.id.path.startsWith("recipes/") && change.id.path.endsWith(".json")

    override fun apply(change: SmeChange): SmeApply {
        val server = SmeServerRuntime.server ?: return SmeApply.NEEDS_FULL
        if (change.deleted) {
            return drop(server, ResourceLocation(change.id.namespace, change.id.path.removePrefix("recipes/").removeSuffix(".json")))
        }
        val recipeId = ResourceLocation(change.id.namespace, change.id.path.removePrefix("recipes/").removeSuffix(".json"))
        val json = readJson(change) ?: return SmeApply.FAILED
        val recipe = try {
            RecipeManager.fromJson(recipeId, json)
        } catch (e: Exception) {
            EngineLog.channel("Runtime").warn("Рецепт {} не разобран: {}", recipeId, e.toString())
            return SmeApply.FAILED
        }
        val manager = server.recipeManager
        val next = ArrayList<Recipe<*>>(manager.recipes.size + 1)
        for (existing in manager.recipes) {
            if (existing.id != recipeId) next += existing
        }
        next += recipe
        publish(server, next)
        return SmeApply.APPLIED
    }

    private fun drop(server: MinecraftServer, recipeId: ResourceLocation): SmeApply {
        val manager = server.recipeManager
        val next = manager.recipes.filter { it.id != recipeId }
        if (next.size == manager.recipes.size) {
            return SmeApply.APPLIED
        }
        publish(server, next)
        return SmeApply.APPLIED
    }

    private fun publish(server: MinecraftServer, recipes: Collection<Recipe<*>>) {
        server.recipeManager.replaceRecipes(recipes)
        for (player in server.playerList.players) {
            player.connection.send(net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket(recipes))
        }
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
object StoryDomain : SmeReloadDomain {

    override val id = "story"
    override val title = "Истории"
    override val side = SmeSide.SERVER

    private const val DIALOGUES = "storymodengine/dialogues/"
    private const val QUESTS = "storymodengine/quests/"
    private const val CUTSCENES = "storymodengine/cutscenes/"

    override fun accepts(change: SmeChange): Boolean {
        if (change.packType != PackType.SERVER_DATA) return false
        val path = change.id.path
        if (path.startsWith(CUTSCENES) && com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.isContainerPath(path)) return true
        if (!path.endsWith(".json")) return false
        return path.startsWith(DIALOGUES) || path.startsWith(QUESTS) || path.startsWith(CUTSCENES)
    }

    override fun apply(change: SmeChange): SmeApply {
        if (change.id.path.startsWith(CUTSCENES) && com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.isContainerPath(change.id.path)) {
            return applyContainer(change)
        }
        if (change.deleted) {
            if (change.id.path.startsWith(DIALOGUES)) {
                DialogueRegistry.unregister(trimmed(change, DIALOGUES))
                return SmeApply.APPLIED
            }
            if (change.id.path.startsWith(QUESTS)) {
                QuestRegistry.unregister(trimmed(change, QUESTS))
                return SmeApply.APPLIED
            }
            val id = trimmed(change, CUTSCENES)
            CutsceneRegistry.unregister(id)
            com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.remove(id)
            com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.removeFile(change.id)
            com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.broadcast(id, null)
                com.dimalab.storymodengine.common.cinematic.CinematicManager.hotSwap(id)
            return SmeApply.APPLIED
        }
        val json = readJson(change) ?: return SmeApply.FAILED
        val path = change.id.path
        return when {
            path.startsWith(DIALOGUES) -> {
                DialogueRegistry.register(DialogueJsonLoader.parse(trimmed(change, DIALOGUES), json))
                SmeApply.APPLIED
            }
            path.startsWith(QUESTS) -> {
                QuestRegistry.register(QuestJsonLoader.parse(trimmed(change, QUESTS), json))
                SmeApply.APPLIED
            }
            path.startsWith(CUTSCENES) -> {
                val id = trimmed(change, CUTSCENES)
                CutsceneRegistry.register(CutsceneJsonLoader.parse(id, json))
                com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.put(id, json)
                com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.putFile(change.id, listOf(id), null)
                com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.broadcast(id, json)
                com.dimalab.storymodengine.common.cinematic.CinematicManager.hotSwap(id)
                SmeApply.APPLIED
            }
            else -> SmeApply.NOT_MINE
        }
    }

    private fun applyContainer(change: SmeChange): SmeApply {
        val previous = com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.idsOf(change.id)
        if (change.deleted) {
            for (id in com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.removeFile(change.id)) {
                CutsceneRegistry.unregister(id)
                com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.remove(id)
                com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.broadcast(id, null)
                com.dimalab.storymodengine.common.cinematic.CinematicManager.hotSwap(id)
            }
            return SmeApply.APPLIED
        }
        val container = readContainer(change) ?: return SmeApply.FAILED
        val entries = com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.entries(change.id, container.root)
        val definitions = entries.map { (id, json) -> Triple(id, json, CutsceneJsonLoader.parse(id, json)) }
        for (id in previous) {
            if (id in entries.keys) continue
            CutsceneRegistry.unregister(id)
            com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.remove(id)
            com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.broadcast(id, null)
                com.dimalab.storymodengine.common.cinematic.CinematicManager.hotSwap(id)
        }
        for ((id, json, definition) in definitions) {
            CutsceneRegistry.register(definition)
            com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.put(id, json)
            com.dimalab.storymodengine.common.cinematic.network.CutsceneSync.broadcast(id, json)
                com.dimalab.storymodengine.common.cinematic.CinematicManager.hotSwap(id)
        }
        com.dimalab.storymodengine.common.cinematic.json.CutsceneSources.putFile(change.id, entries.keys.toList(), container)
        return SmeApply.APPLIED
    }

    private fun readContainer(change: SmeChange): com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile? {
        when (val payload = change.payload) {
            is com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile -> return payload
            is JsonObject -> return com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile(payload)
            is ByteArray -> return com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.decode(payload)
        }
        val path = change.path ?: return null
        return try {
            com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.decode(java.nio.file.Files.readAllBytes(path))
        } catch (e: Exception) {
            EngineLog.channel("Runtime").warn("Не удалось прочитать {}: {}", change.id, e.toString())
            null
        }
    }

    private fun trimmed(change: SmeChange, prefix: String): ResourceLocation =
        ResourceLocation(change.id.namespace, change.id.path.removePrefix(prefix).removeSuffix(".json"))
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
object ScriptDomain : SmeReloadDomain {

    override val id = "script"
    override val title = "Сценарии"
    override val side = SmeSide.SERVER

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.SERVER_DATA && com.dimalab.storymodengine.common.scripting.SmeScripts.isScriptPath(change.id.path)

    override fun apply(change: SmeChange): SmeApply {
        val server = SmeServerRuntime.server ?: return SmeApply.NEEDS_FULL
        val sources = LinkedHashMap(com.dimalab.storymodengine.common.scripting.SmeScripts.read(server.resourceManager))
        if (change.deleted) {
            sources.remove(change.id)
        } else {
            val text = (change.payload as? String) ?: change.path?.let {
                try {
                    java.nio.file.Files.readString(it)
                } catch (e: Exception) {
                    EngineLog.channel("Runtime").warn("Не удалось прочитать {}: {}", change.id, e.toString())
                    null
                }
            }
            if (text != null) sources[change.id] = text
        }
        com.dimalab.storymodengine.common.scripting.SmeScripts.loadAll(sources)
        return SmeApply.APPLIED
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
object ItemDomain : SmeReloadDomain {

    override val id = "item"
    override val title = "Предметы"
    override val side = SmeSide.SERVER

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.SERVER_DATA &&
            com.dimalab.storymodengine.common.item.ItemDefinitions.itemIdOfFile(change.id) != null

    override fun apply(change: SmeChange): SmeApply {
        val itemId = com.dimalab.storymodengine.common.item.ItemDefinitions.itemIdOfFile(change.id) ?: return SmeApply.NOT_MINE
        if (change.deleted) {
            com.dimalab.storymodengine.common.item.ItemDefinitions.remove(itemId)
            return SmeApply.APPLIED
        }
        val text = (change.payload as? String) ?: change.path?.let {
            try {
                java.nio.file.Files.readString(it)
            } catch (e: Exception) {
                null
            }
        } ?: return SmeApply.FAILED
        val definition = try {
            com.dimalab.storymodengine.common.item.ItemDefinition.parse(itemId, text)
        } catch (e: Exception) {
            EngineLog.channel("Runtime").warn("Предмет {} не разобран: {}", itemId, e.toString())
            return SmeApply.FAILED
        }
        com.dimalab.storymodengine.common.item.ItemDefinitions.put(definition)
        com.dimalab.storymodengine.common.item.ItemSync.broadcast(definition)
        if (com.dimalab.storymodengine.common.item.ItemDefinitions.needsRestart(definition)) {
            EngineLog.channel("Runtime").info("Предмет {} сохранён; чтобы зарегистрировать его id или новый тип, перезапустите игру", itemId)
        }
        return SmeApply.APPLIED
    }
}

@com.dimalab.storymodengine.api.runtime.SmeRuntimeDomain
object NpcTemplateDomain : SmeReloadDomain {

    override val id = "npc_template"
    override val title = "Шаблоны NPC"
    override val side = SmeSide.SERVER

    override fun accepts(change: SmeChange): Boolean =
        change.packType == PackType.SERVER_DATA &&
            com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.idOfFile(change.id) != null

    override fun apply(change: SmeChange): SmeApply {
        val templateId = com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.idOfFile(change.id) ?: return SmeApply.NOT_MINE
        if (change.deleted) {
            com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.remove(templateId)
            com.dimalab.storymodengine.common.entity.npc.NpcTemplateSync.broadcast()
            return SmeApply.APPLIED
        }
        val json = readJson(change) ?: return SmeApply.FAILED
        val template = try {
            com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate.parse(templateId, json)
        } catch (e: Exception) {
            EngineLog.channel("Runtime").warn("Шаблон NPC {} не разобран: {}", templateId, e.toString())
            return SmeApply.FAILED
        }
        com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.put(template)
        com.dimalab.storymodengine.common.entity.npc.template.NpcTemplateApplier.refreshAll(templateId)
        com.dimalab.storymodengine.common.entity.npc.NpcTemplateSync.broadcast()
        return SmeApply.APPLIED
    }
}

private fun readJson(change: SmeChange): JsonObject? {
    (change.payload as? JsonObject)?.let { return it }
    val path = change.path ?: return null
    return try {
        JsonParser.parseString(java.nio.file.Files.readString(path)).asJsonObject
    } catch (e: Exception) {
        EngineLog.channel("Runtime").warn("Не удалось прочитать {}: {}", change.id, e.toString())
        null
    }
}

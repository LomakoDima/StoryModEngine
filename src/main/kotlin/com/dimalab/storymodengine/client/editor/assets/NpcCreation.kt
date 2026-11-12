package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.docs.NpcTemplateDocument
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import net.minecraft.resources.ResourceLocation

enum class NpcPreset(val title: String, val icon: String, val hint: String) {
    EMPTY("Пустой", "npc", "просто стоит — всё настроите сами"),
    VILLAGER("Житель", "npc", "гуляет у дома, смотрит на игрока; что говорит — решите в «Взаимодействиях»"),
    GUARD("Стражник", "npc", "в броне, ходит по маршруту, бьёт монстров"),
    TRADER("Торговец", "npc", "стоит на месте, неуязвим, по ПКМ открывает магазин"),
}

object NpcCreation {

    var dialogOpen by mutableStateOf(false)
    var fileName by mutableStateOf("")
    var displayName by mutableStateOf("")
    var namespace by mutableStateOf("")
    var preset by mutableStateOf(NpcPreset.VILLAGER)

    fun open() {
        fileName = ""
        displayName = ""
        namespace = com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace
        preset = NpcPreset.VILLAGER
        dialogOpen = true
    }

    fun create() {
        val path = ItemCreation.sanitize(fileName.ifBlank { displayName }).let { if (it == "new_item") "new_npc" else it }
        val id = ResourceLocation(ItemCreation.sanitizeNamespace(namespace), path)
        val fileId = NpcTemplates.fileId(id)
        if (ProjectPack.containsData(fileId) || NpcTemplates.get(id) != null) {
            EditorNotifications.error("Не создано", "Шаблон NPC $id уже есть")
            return
        }
        val json = preset(id, preset, displayName.trim().ifEmpty { path })
        NpcTemplateDocument.putDraft(fileId, json)
        dialogOpen = false
        EditorDocuments.openEditor(AssetIndex.npcEntry(fileId, displayName.trim().ifEmpty { path }, null))
    }

    fun preset(id: ResourceLocation, preset: NpcPreset, name: String): JsonObject {
        var json = NpcTemplate.defaults(id).toJson()
        fun put(path: String, value: JsonElement) {
            json = NpcTemplate.with(json, path, value)
        }
        put("appearance.displayName", JsonPrimitive(name))
        when (preset) {
            NpcPreset.EMPTY -> {
                put("behavior.mode", JsonPrimitive("stationary"))
                put("behavior.wander.enabled", JsonPrimitive(false))
            }
            NpcPreset.VILLAGER -> {
                put("behavior.wander.radius", JsonPrimitive(12))
                put("behavior.wander.speed", JsonPrimitive(0.8))
                put("behavior.lookAtPlayer.enabled", JsonPrimitive(true))
            }
            NpcPreset.GUARD -> {
                put("stats.health", JsonPrimitive(40))
                put("stats.attributes", JsonObject().also { it.addProperty("minecraft:generic.attack_damage", 6.0) })
                put("behavior.wander.enabled", JsonPrimitive(false))
                put("behavior.attackMonsters.enabled", JsonPrimitive(true))
                put("behavior.stayHome.enabled", JsonPrimitive(true))
                put("behavior.stayHome.radius", JsonPrimitive(24))
                put("behavior.patrol.enabled", JsonPrimitive(true))
                put("behavior.patrol.points", JsonArray().also { points ->
                    for ((x, z) in listOf(0 to 0, 6 to 0, 6 to 6, 0 to 6)) {
                        points.add(JsonObject().also {
                            it.addProperty("x", x)
                            it.addProperty("y", 0)
                            it.addProperty("z", z)
                            it.addProperty("wait", 40)
                        })
                    }
                })
                put("equipment.head", JsonPrimitive("minecraft:iron_helmet"))
                put("equipment.chest", JsonPrimitive("minecraft:iron_chestplate"))
                put("equipment.mainhand", JsonPrimitive("minecraft:iron_sword"))
            }
            NpcPreset.TRADER -> {
                put("behavior.mode", JsonPrimitive("stationary"))
                put("behavior.wander.enabled", JsonPrimitive(false))
                put("stats.invulnerable", JsonPrimitive(true))
                put("inventory.size", JsonPrimitive(9))
                put("interaction.onInteract.type", JsonPrimitive("shop"))
            }
        }
        return json
    }
}

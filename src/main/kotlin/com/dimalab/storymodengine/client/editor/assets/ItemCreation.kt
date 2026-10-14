package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.docs.ItemDocument
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.item.ItemDefinition
import com.dimalab.storymodengine.common.item.ItemDefinitions
import net.minecraft.resources.ResourceLocation
import java.util.Locale

enum class ItemTemplate(val title: String, val icon: String) {
    EMPTY("Пустой", "item"),
    SWORD("Меч", "item"),
    PICKAXE("Кирка", "item"),
    FOOD("Еда", "item"),
    ARMOR("Броня", "item"),
}

object ItemCreation {

    var dialogOpen by mutableStateOf(false)
    var fileName by mutableStateOf("")
    var displayName by mutableStateOf("")
    var namespace by mutableStateOf("")
    var template by mutableStateOf(ItemTemplate.SWORD)
    var armorSlot by mutableStateOf("armor_chest")

    fun open() {
        fileName = ""
        displayName = ""
        namespace = com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace
        template = ItemTemplate.SWORD
        armorSlot = "armor_chest"
        dialogOpen = true
    }

    fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '/') it else '_' }.joinToString("")
        return cleaned.trim('_', '/').ifEmpty { "new_item" }
    }

    fun sanitizeNamespace(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' || it == '-' }
        return cleaned.ifEmpty { com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace }
    }

    fun create() {
        val path = sanitize(fileName.ifBlank { displayName })
        val itemId = ResourceLocation(sanitizeNamespace(namespace), path)
        val fileId = ItemDefinitions.fileId(itemId)
        if (ProjectPack.containsData(fileId) || ItemDefinitions.contains(itemId)) {
            EditorNotifications.error("Не создано", "Предмет $itemId уже есть")
            return
        }
        val definition = template(itemId, template, armorSlot, displayName.trim())
        ItemDocument.putDraft(fileId, definition)
        dialogOpen = false
        EditorDocuments.openEditor(AssetIndex.itemEntry(fileId, definition.name(), null))
    }

    fun template(id: ResourceLocation, template: ItemTemplate, armorSlot: String, name: String): ItemDefinition {
        val kind = if (template == ItemTemplate.ARMOR) armorSlot else ItemDefinition.KIND_ITEM
        val base = ItemDefinition.empty(id, kind)
        val title = name.ifEmpty { base.name() }
        return when (template) {
            ItemTemplate.EMPTY -> withName(base, title)
            ItemTemplate.SWORD -> ItemDefinition(id, kind, title, listOf(), "common", 1, false, false, base.icon(), "", true, mapOf(),
                ItemDefinition.Weapon(7f, 1.6f), 250, 14, ItemDefinition.Tool(listOf("sword"), "iron", 1.5f), null, null)
            ItemTemplate.PICKAXE -> ItemDefinition(id, kind, title, listOf(), "common", 1, false, false, base.icon(), "", true, mapOf(),
                ItemDefinition.Weapon(4f, 1.2f), 250, 14, ItemDefinition.Tool(listOf("pickaxe"), "iron", 6f), null, null)
            ItemTemplate.FOOD -> ItemDefinition(id, kind, title, listOf(), "common", 64, false, false, base.icon(), "", false, mapOf(),
                null, 0, 0, null, ItemDefinition.Food(6, 0.6f, false, false, false, listOf()), null)
            ItemTemplate.ARMOR -> withName(base, title)
        }
    }

    private fun withName(base: ItemDefinition, title: String): ItemDefinition = ItemDefinition(
        base.id(), base.kind(), title, base.description(), base.rarity(), base.stack(), base.foil(), base.fireResistant(), base.icon(),
        base.model(), base.handheld(), base.display(), base.weapon(), base.durability(), base.enchantability(), base.tool(), base.food(), base.armor(),
    )
}

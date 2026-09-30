package com.dimalab.storymodengine.client.editor.assetedit.recipe

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries

enum class RecipeStation { GRID, SHAPELESS, COOKING, CUTTING, SMITHING }

enum class RecipeType(val id: String, val title: String, val station: RecipeStation, val icon: String) {
    CRAFTING_SHAPED("minecraft:crafting_shaped", "Верстак, по форме", RecipeStation.GRID, "grid"),
    CRAFTING_SHAPELESS("minecraft:crafting_shapeless", "Верстак, без формы", RecipeStation.SHAPELESS, "container"),
    SMELTING("minecraft:smelting", "Печь", RecipeStation.COOKING, "material"),
    BLASTING("minecraft:blasting", "Доменная печь", RecipeStation.COOKING, "material"),
    SMOKING("minecraft:smoking", "Коптильня", RecipeStation.COOKING, "material"),
    CAMPFIRE_COOKING("minecraft:campfire_cooking", "Костёр", RecipeStation.COOKING, "material"),
    STONECUTTING("minecraft:stonecutting", "Камнерез", RecipeStation.CUTTING, "block"),
    SMITHING_TRANSFORM("minecraft:smithing_transform", "Кузнечный стол, превращение", RecipeStation.SMITHING, "item"),
    SMITHING_TRIM("minecraft:smithing_trim", "Кузнечный стол, отделка", RecipeStation.SMITHING, "item");

    val resultIsString: Boolean get() = station == RecipeStation.COOKING || station == RecipeStation.CUTTING
    val hasResult: Boolean get() = this != SMITHING_TRIM
    val hasGroup: Boolean get() = station != RecipeStation.SMITHING
    val hasExperience: Boolean get() = station == RecipeStation.COOKING
    val hasCookingTime: Boolean get() = station == RecipeStation.COOKING
    val hasTopLevelCount: Boolean get() = station == RecipeStation.CUTTING
    val hasResultCount: Boolean get() = station == RecipeStation.GRID || station == RecipeStation.SHAPELESS
    val hasNotification: Boolean get() = station == RecipeStation.GRID || station == RecipeStation.SHAPELESS

    val categories: List<String>
        get() = when (station) {
            RecipeStation.GRID, RecipeStation.SHAPELESS -> listOf("building", "redstone", "equipment", "misc")
            RecipeStation.COOKING -> listOf("food", "blocks", "misc")
            else -> emptyList()
        }

    val defaultCookingTime: Int
        get() = when (this) {
            SMELTING -> 200
            BLASTING, SMOKING -> 100
            CAMPFIRE_COOKING -> 600
            else -> 200
        }

    companion object {
        fun allTypeIds(): List<String> {
            val known = entries.map { it.id }
            val registered = net.minecraft.core.registries.BuiltInRegistries.RECIPE_SERIALIZER.keySet()
                .map { it.toString() }
                .filter { it !in known }
                .sorted()
            return known + registered
        }

        fun titleOf(id: String): String = of(id)?.title ?: id

        fun of(id: String?): RecipeType? {
            val full = if (id != null && !id.contains(':')) "minecraft:$id" else id
            return entries.firstOrNull { it.id == full }
        }
    }
}

object RecipeIngredientTypes {
    const val ITEM = "minecraft:item"
    const val NBT = "forge:nbt"
    const val PARTIAL_NBT = "forge:partial_nbt"
    const val COMPOUND = "forge:compound"
    const val DIFFERENCE = "forge:difference"
    const val INTERSECTION = "forge:intersection"

    val all = listOf(ITEM, NBT, PARTIAL_NBT, COMPOUND, DIFFERENCE, INTERSECTION)

    fun title(id: String): String = when (id) {
        ITEM -> "Предмет или тег"
        NBT -> "Строго по NBT"
        PARTIAL_NBT -> "Частично по NBT"
        COMPOUND -> "Объединение"
        DIFFERENCE -> "Разность"
        INTERSECTION -> "Пересечение"
        else -> id
    }

    fun usesNbt(id: String): Boolean = id == NBT || id == PARTIAL_NBT

    fun valid(snbt: String): String? {
        if (snbt.isBlank()) return null
        return try {
            net.minecraft.nbt.TagParser.parseTag(snbt)
            null
        } catch (e: Exception) {
            e.message ?: "NBT не разобран"
        }
    }
}

class RecipeChoice(val item: String?, val tag: String?, val type: String = RecipeIngredientTypes.ITEM, val nbt: String = "") {

    val isEmpty: Boolean get() = item.isNullOrBlank() && tag.isNullOrBlank()

    val label: String get() = tag?.let { "#$it" } ?: item ?: ""

    fun toJson(): JsonObject {
        val json = JsonObject()
        if (type != RecipeIngredientTypes.ITEM) json.addProperty("type", type)
        if (!tag.isNullOrBlank()) json.addProperty("tag", tag) else json.addProperty("item", item ?: "")
        if (RecipeIngredientTypes.usesNbt(type) && nbt.isNotBlank()) json.addProperty("nbt", nbt)
        return json
    }

    fun withType(next: String): RecipeChoice = RecipeChoice(item, tag, next, nbt)

    fun withNbt(next: String): RecipeChoice = RecipeChoice(item, tag, type, next)

    companion object {
        val EMPTY = RecipeChoice(null, null)

        fun item(id: String) = RecipeChoice(id, null)

        fun tag(id: String) = RecipeChoice(null, id)

        fun of(element: JsonElement?): RecipeChoice {
            val json = element?.takeIf { it.isJsonObject }?.asJsonObject ?: return EMPTY
            val type = RecipeJson.string(json, "type") ?: RecipeIngredientTypes.ITEM
            val nbt = RecipeJson.string(json, "nbt") ?: ""
            val tag = RecipeJson.string(json, "tag")
            if (!tag.isNullOrBlank()) return RecipeChoice(null, tag, type, nbt)
            return RecipeChoice(RecipeJson.string(json, "item"), null, type, nbt)
        }
    }
}

class RecipeIngredient(val choices: List<RecipeChoice>) {

    val primary: RecipeChoice get() = choices.firstOrNull() ?: RecipeChoice.EMPTY

    val isEmpty: Boolean get() = choices.none { !it.isEmpty }

    val label: String
        get() = when {
            isEmpty -> ""
            choices.size == 1 -> primary.label
            else -> primary.label + " +" + (choices.size - 1)
        }

    fun toJson(): JsonElement? {
        val kept = choices.filter { !it.isEmpty }
        if (kept.isEmpty()) return null
        if (kept.size == 1) return kept[0].toJson()
        val array = JsonArray()
        for (choice in kept) array.add(choice.toJson())
        return array
    }

    fun withPrimary(choice: RecipeChoice): RecipeIngredient {
        val next = ArrayList(choices)
        if (next.isEmpty()) next += choice else next[0] = choice
        return RecipeIngredient(next)
    }

    fun plus(choice: RecipeChoice): RecipeIngredient = RecipeIngredient(choices.filter { !it.isEmpty } + choice)

    fun without(index: Int): RecipeIngredient =
        RecipeIngredient(choices.filterIndexed { position, _ -> position != index })

    fun move(from: Int, to: Int): RecipeIngredient {
        if (from !in choices.indices || to !in choices.indices || from == to) return this
        val next = ArrayList(choices)
        val moved = next.removeAt(from)
        next.add(to, moved)
        return RecipeIngredient(next)
    }

    companion object {
        val EMPTY = RecipeIngredient(emptyList())

        fun single(choice: RecipeChoice) = RecipeIngredient(listOf(choice))

        fun of(element: JsonElement?): RecipeIngredient {
            if (element == null || element.isJsonNull) return EMPTY
            if (element.isJsonArray) {
                return RecipeIngredient(element.asJsonArray.map { RecipeChoice.of(it) }.filter { !it.isEmpty })
            }
            val choice = RecipeChoice.of(element)
            return if (choice.isEmpty) EMPTY else single(choice)
        }
    }
}

object RecipeJson {

    fun string(owner: JsonObject, key: String): String? {
        val value = owner.get(key) ?: return null
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isString) value.asString else null
    }

    fun number(owner: JsonObject, key: String, fallback: Double): Double {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isNumber) value.asDouble else fallback
    }

    fun bool(owner: JsonObject, key: String, fallback: Boolean): Boolean {
        val value = owner.get(key) ?: return fallback
        return if (value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) value.asBoolean else fallback
    }

    fun obj(owner: JsonObject, key: String): JsonObject {
        val existing = owner.get(key)
        if (existing != null && existing.isJsonObject) return existing.asJsonObject
        val created = JsonObject()
        owner.add(key, created)
        return created
    }

    fun objOrNull(owner: JsonObject, key: String): JsonObject? = owner.get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    fun array(owner: JsonObject, key: String): JsonArray {
        val existing = owner.get(key)
        if (existing != null && existing.isJsonArray) return existing.asJsonArray
        val created = JsonArray()
        owner.add(key, created)
        return created
    }

    fun arrayOrNull(owner: JsonObject, key: String): JsonArray? = owner.get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    fun strings(array: JsonArray?): List<String> =
        array?.mapNotNull { if (it.isJsonPrimitive && it.asJsonPrimitive.isString) it.asString else null } ?: emptyList()

    fun put(owner: JsonObject, key: String, value: JsonElement?) {
        if (value == null) owner.remove(key) else owner.add(key, value)
    }

    fun itemExists(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        val location = ResourceLocation.tryParse(id) ?: return false
        return ForgeRegistries.ITEMS.containsKey(location)
    }

    fun tagExists(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        val location = ResourceLocation.tryParse(id) ?: return false
        return ForgeRegistries.ITEMS.tags()?.stream()?.anyMatch { it.key.location() == location } ?: false
    }
}

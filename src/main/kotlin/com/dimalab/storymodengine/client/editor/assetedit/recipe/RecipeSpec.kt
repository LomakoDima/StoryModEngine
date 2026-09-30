package com.dimalab.storymodengine.client.editor.assetedit.recipe

import com.google.gson.JsonArray
import com.google.gson.JsonObject

class RecipeSpec(val root: JsonObject) {

    val type: RecipeType get() = RecipeType.of(RecipeJson.string(root, "type")) ?: RecipeType.CRAFTING_SHAPED

    val rawType: String get() = RecipeJson.string(root, "type") ?: RecipeType.CRAFTING_SHAPED.id

    var group: String
        get() = RecipeJson.string(root, "group") ?: ""
        set(value) {
            if (value.isBlank()) root.remove("group") else root.addProperty("group", value)
        }

    var category: String
        get() = RecipeJson.string(root, "category") ?: ""
        set(value) {
            if (value.isBlank()) root.remove("category") else root.addProperty("category", value)
        }

    var notification: Boolean
        get() = RecipeJson.bool(root, "show_notification", true)
        set(value) = root.addProperty("show_notification", value)

    var experience: Double
        get() = RecipeJson.number(root, "experience", 0.0)
        set(value) = root.addProperty("experience", trim(value))

    var cookingTime: Int
        get() = RecipeJson.number(root, "cookingtime", type.defaultCookingTime.toDouble()).toInt()
        set(value) = root.addProperty("cookingtime", value.coerceAtLeast(1))

    var resultCount: Int
        get() = when {
            type.hasTopLevelCount -> RecipeJson.number(root, "count", 1.0).toInt()
            else -> RecipeJson.objOrNull(root, "result")?.let { RecipeJson.number(it, "count", 1.0).toInt() } ?: 1
        }
        set(value) {
            val count = value.coerceIn(1, 64)
            if (type.hasTopLevelCount) {
                root.addProperty("count", count)
                return
            }
            val result = RecipeJson.obj(root, "result")
            if (count <= 1) result.remove("count") else result.addProperty("count", count)
        }

    var resultItem: String
        get() = when {
            type.resultIsString -> RecipeJson.string(root, "result") ?: ""
            else -> RecipeJson.objOrNull(root, "result")?.let { RecipeJson.string(it, "item") } ?: ""
        }
        set(value) {
            if (type.resultIsString) {
                if (value.isBlank()) root.remove("result") else root.addProperty("result", value)
                return
            }
            if (value.isBlank() && RecipeJson.objOrNull(root, "result") == null) return
            val result = RecipeJson.obj(root, "result")
            if (value.isBlank()) result.remove("item") else result.addProperty("item", value)
        }

    var resultNbt: String
        get() = RecipeJson.objOrNull(root, "result")?.let { RecipeJson.string(it, "nbt") } ?: ""
        set(value) {
            if (type.resultIsString) return
            val result = RecipeJson.obj(root, "result")
            if (value.isBlank()) result.remove("nbt") else result.addProperty("nbt", value)
        }

    fun conditions(): JsonArray = RecipeJson.array(root, "conditions")

    fun conditionList(): List<JsonObject> =
        RecipeJson.arrayOrNull(root, "conditions")?.mapNotNull { it.takeIf { item -> item.isJsonObject }?.asJsonObject } ?: emptyList()

    fun addCondition(type: String) {
        val condition = JsonObject()
        condition.addProperty("type", type)
        conditions().add(condition)
    }

    fun removeCondition(index: Int) {
        val array = RecipeJson.arrayOrNull(root, "conditions") ?: return
        if (index in 0 until array.size()) array.remove(index)
        if (array.size() == 0) root.remove("conditions")
    }

    val pattern: List<String> get() = RecipeJson.strings(RecipeJson.arrayOrNull(root, "pattern"))

    fun setPattern(rows: List<String>) {
        val array = JsonArray()
        for (row in rows) array.add(row)
        root.add("pattern", array)
    }

    fun keys(): JsonObject = RecipeJson.obj(root, "key")

    fun keyIngredient(symbol: Char): RecipeIngredient =
        RecipeIngredient.of(RecipeJson.objOrNull(root, "key")?.get(symbol.toString()))

    fun setKeyIngredient(symbol: Char, ingredient: RecipeIngredient) {
        val keys = keys()
        val json = ingredient.toJson()
        if (json == null) keys.remove(symbol.toString()) else keys.add(symbol.toString(), json)
    }

    fun shapelessIngredients(): List<RecipeIngredient> =
        RecipeJson.arrayOrNull(root, "ingredients")?.map { RecipeIngredient.of(it) } ?: emptyList()

    fun setShapelessIngredients(list: List<RecipeIngredient>) {
        val array = JsonArray()
        for (ingredient in list) ingredient.toJson()?.let { array.add(it) }
        root.add("ingredients", array)
    }

    fun single(key: String): RecipeIngredient = RecipeIngredient.of(root.get(key))

    fun setSingle(key: String, ingredient: RecipeIngredient) {
        RecipeJson.put(root, key, ingredient.toJson())
    }

    fun readGrid(): MutableList<RecipeIngredient> {
        val slots = MutableList(9) { RecipeIngredient.EMPTY }
        val rows = pattern
        for (row in rows.indices) {
            if (row > 2) break
            val line = rows[row]
            for (column in line.indices) {
                if (column > 2) break
                val symbol = line[column]
                if (symbol == ' ') continue
                slots[row * 3 + column] = keyIngredient(symbol)
            }
        }
        return slots
    }

    fun writeGrid(slots: List<RecipeIngredient>) {
        var minRow = 3
        var maxRow = -1
        var minColumn = 3
        var maxColumn = -1
        for (index in 0 until 9) {
            if (slots.getOrElse(index) { RecipeIngredient.EMPTY }.isEmpty) continue
            val row = index / 3
            val column = index % 3
            if (row < minRow) minRow = row
            if (row > maxRow) maxRow = row
            if (column < minColumn) minColumn = column
            if (column > maxColumn) maxColumn = column
        }
        if (maxRow < 0) {
            setPattern(listOf(" "))
            root.remove("key")
            return
        }
        val symbols = LinkedHashMap<String, Char>()
        val keys = JsonObject()
        val rows = ArrayList<String>()
        for (row in minRow..maxRow) {
            val builder = StringBuilder()
            for (column in minColumn..maxColumn) {
                val ingredient = slots.getOrElse(row * 3 + column) { RecipeIngredient.EMPTY }
                val json = ingredient.toJson()
                if (json == null) {
                    builder.append(' ')
                    continue
                }
                val fingerprint = json.toString()
                val symbol = symbols.getOrPut(fingerprint) {
                    val candidate = SYMBOLS.firstOrNull { it !in symbols.values } ?: SYMBOLS.first()
                    keys.add(candidate.toString(), json)
                    candidate
                }
                builder.append(symbol)
            }
            rows += builder.toString()
        }
        setPattern(rows)
        root.add("key", keys)
    }

    fun applyType(next: RecipeType) {
        val previous = type
        if (previous == next) return
        val carriedResult = resultItem
        val carriedCount = resultCount
        root.addProperty("type", next.id)
        for (key in TYPE_FIELDS) root.remove(key)
        if (next.hasGroup && previous.hasGroup) {
            RecipeJson.string(root, "group")?.let { root.addProperty("group", it) }
        } else if (!next.hasGroup) {
            root.remove("group")
        }
        val category = RecipeJson.string(root, "category")
        if (next.categories.isEmpty()) {
            root.remove("category")
        } else if (category == null || category !in next.categories) {
            root.addProperty("category", next.categories.last())
        }
        if (next.hasNotification) root.addProperty("show_notification", true) else root.remove("show_notification")
        if (next.hasCookingTime) root.addProperty("cookingtime", next.defaultCookingTime)
        if (next.hasExperience) root.addProperty("experience", trim(0.1))
        when (next.station) {
            RecipeStation.GRID -> writeGrid(List(9) { RecipeIngredient.EMPTY })
            RecipeStation.SHAPELESS -> setShapelessIngredients(emptyList())
            RecipeStation.COOKING, RecipeStation.CUTTING -> {
                setSingle("ingredient", RecipeIngredient.EMPTY)
                if (next.hasTopLevelCount) root.addProperty("count", 1)
            }
            RecipeStation.SMITHING -> {
                setSingle("template", RecipeIngredient.EMPTY)
                setSingle("base", RecipeIngredient.EMPTY)
                setSingle("addition", RecipeIngredient.EMPTY)
            }
        }
        if (next.hasResult && carriedResult.isNotBlank()) {
            resultItem = carriedResult
            if (next.hasResultCount || next.hasTopLevelCount) resultCount = carriedCount
        }
    }

    companion object {
        private const val SYMBOLS = "#XYZABCDE"

        private val TYPE_FIELDS = listOf(
            "pattern", "key", "ingredients", "ingredient",
            "template", "base", "addition",
            "cookingtime", "experience", "count", "show_notification",
        )

        fun template(type: RecipeType): JsonObject {
            val root = JsonObject()
            root.addProperty("type", RecipeType.CRAFTING_SHAPED.id)
            val spec = RecipeSpec(root)
            spec.applyType(type)
            if (type == RecipeType.CRAFTING_SHAPED) {
                root.addProperty("type", type.id)
                spec.setPattern(listOf(" "))
                type.categories.lastOrNull()?.let { root.addProperty("category", it) }
                root.addProperty("show_notification", true)
            }
            return root
        }

        private fun trim(value: Double): Number {
            val rounded = Math.round(value * 1000.0) / 1000.0
            return if (rounded == Math.floor(rounded) && Math.abs(rounded) < 1.0e9) rounded.toInt() else rounded
        }
    }

    private fun trim(value: Double): Number = Companion.trim(value)
}

package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.item.ItemDefinition
import com.dimalab.storymodengine.common.item.ItemDefinitions
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType

class ItemEdit(source: ItemDefinition) {
    var kind: String = source.kind()
    var name: String = source.name()
    var description: List<String> = source.description()
    var rarity: String = source.rarity()
    var stack: Int = source.stack()
    var foil: Boolean = source.foil()
    var fireResistant: Boolean = source.fireResistant()
    var icon: String = source.icon() ?: ""
    var model: String = source.model() ?: ""
    var handheld: Boolean = source.handheld()
    var display: MutableMap<String, ItemDefinition.Display> = LinkedHashMap(source.display())
    var weapon: ItemDefinition.Weapon? = source.weapon()
    var durability: Int = source.durability()
    var enchantability: Int = source.enchantability()
    var tool: ItemDefinition.Tool? = source.tool()
    var food: ItemDefinition.Food? = source.food()
    var armor: ItemDefinition.Armor? = source.armor()

    fun build(id: ResourceLocation): ItemDefinition = ItemDefinition(
        id, kind, name, description, rarity, stack, foil, fireResistant, icon, model, handheld, LinkedHashMap(display),
        weapon, durability, enchantability, tool, food, armor,
    )
}

class ItemDocument(entry: AssetEntry) : AssetDocument(entry) {

    val itemId: ResourceLocation = ItemDefinitions.itemIdOfFile(entry.id) ?: entry.id
    val scriptFileId: ResourceLocation = ResourceLocation(itemId.namespace, "storymodengine/stories/items/${itemId.path}.sme")

    var definition by mutableStateOf(ItemDefinition.empty(itemId, ItemDefinition.KIND_ITEM))
        private set
    var script: ScriptDocument? = null

    private var saved: ItemDefinition? = null
    private var seeded = false

    override val editable: Boolean get() = true
    override val packType: PackType get() = PackType.SERVER_DATA
    override val saveHint: String get() = "Сохранить предмет и его логику (Ctrl+S)"
    override val startsDirty: Boolean get() = seeded

    val registered: Boolean get() = ItemDefinitions.isRegistered(itemId)
    val needsRestart: Boolean get() = ItemDefinitions.needsRestart(definition)

    override fun read() {
        val draft = drafts.remove(entry.id)
        seeded = draft != null
        definition = draft ?: readSaved() ?: throw IllegalStateException("Определение предмета не найдено")
        saved = if (seeded) null else definition
    }

    private fun readSaved(): ItemDefinition? {
        ProjectPack.readDataBytes(entry.id)?.let { return ItemDefinition.parse(itemId, String(it, Charsets.UTF_8)) }
        return ItemDefinitions.get(itemId)
    }

    fun update(block: ItemEdit.() -> Unit) {
        val edit = ItemEdit(definition)
        edit.block()
        definition = edit.build(itemId)
        changed()
    }

    fun markScriptChanged() {
        if (!dirty) changed() else touch()
    }

    fun scriptEntry(): AssetEntry = AssetIndex.scriptEntry(scriptFileId, null, AssetSource.RESOURCE_PACK, ProjectPack.ID)

    override fun write() {
        val existed = ProjectPack.containsData(entry.id)
        val before = saved
        ProjectPack.writeDataBytes(entry.id, definition.toPrettyJson().toByteArray(Charsets.UTF_8))
        ItemDefinitions.put(definition)
        saved = definition
        seeded = false
        script?.let { if (it.dirty) it.save() }
        if (!existed) AssetIndex.invalidate()
        val visualChanged = before == null || before.icon() != definition.icon() || before.model() != definition.model() ||
            before.handheld() != definition.handheld() || before.name() != definition.name()
        if (visualChanged) ProjectPack.reload()
        if (needsRestart) {
            EditorNotifications.warning(
                "Нужен перезапуск",
                if (registered) "Тип предмета изменён — новый тип заработает после перезапуска игры"
                else "Предмет ${itemId} появится в игре после перезапуска; превью и логика уже сохранены",
            )
        }
    }

    override fun properties(): List<AssetProperty> {
        val d = definition
        val list = ArrayList<AssetProperty>()
        list += AssetProperty("name", "Название", "Основа", AssetPropertyType.STRING, { d.name() }, { v -> update { name = v as String } })
        list += AssetProperty("description", "Описание", "Основа", AssetPropertyType.TEXT, { d.description().joinToString("\n") },
            { v -> update { description = (v as String).split('\n').filter { it.isNotBlank() } } })
        list += AssetProperty("rarity", "Редкость", "Основа", AssetPropertyType.CHOICE, { d.rarity() }, { v -> update { rarity = v as String } },
            choices = ItemDefinition.RARITIES, choiceLabel = { RARITY_TITLES[it] ?: it })
        list += AssetProperty("stack", "Стак", "Основа", AssetPropertyType.INT, { d.stack() }, { v -> update { stack = (v as Number).toInt() } },
            min = 1.0, max = 64.0, hint = "предметы с прочностью всегда по 1")
        list += AssetProperty("foil", "Блеск", "Основа", AssetPropertyType.BOOL, { d.foil() }, { v -> update { foil = v as Boolean } })
        list += AssetProperty("fire", "Огнестойкий", "Основа", AssetPropertyType.BOOL, { d.fireResistant() }, { v -> update { fireResistant = v as Boolean } })
        list += AssetProperty("kind", "Тип", "Основа", AssetPropertyType.CHOICE, { d.kind() }, { v -> update { applyKind(v as String) } },
            choices = ItemDefinition.KINDS, choiceLabel = { KIND_TITLES[it] ?: it }, hint = "смена типа заработает после перезапуска")

        list += AssetProperty("source", "Вид", "Вид", AssetPropertyType.CHOICE, { if (d.usesModel()) "model" else "icon" },
            { v -> update { if (v == "icon") model = "" else if (model.isEmpty()) model = "player_model" } },
            choices = listOf("icon", "model"), choiceLabel = { if (it == "icon") "Иконка .png" else "3D-модель .gltf/.glb" })
        if (d.usesModel()) {
            list += AssetProperty("model", "Модель", "Вид", AssetPropertyType.STRING, { d.model() }, { v -> update { model = (v as String).trim() } },
                hint = "имя модели из «Модели SME», например sword", path = com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.MODEL)
        } else {
            list += AssetProperty("icon", "Иконка", "Вид", AssetPropertyType.STRING, { d.icon() }, { v -> update { icon = (v as String).trim() } },
                hint = "id текстуры, например ${itemId.namespace}:item/${itemId.path} → assets/${itemId.namespace}/textures/item/${itemId.path}.png",
                path = com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.TEXTURE_ID)
            list += AssetProperty("handheld", "Держать как инструмент", "Вид", AssetPropertyType.BOOL, { d.handheld() }, { v -> update { handheld = v as Boolean } })
        }

        list += AssetProperty("weaponOn", "Оружие", "Оружие", AssetPropertyType.BOOL, { d.weapon() != null },
            { v -> update { weapon = if (v as Boolean) ItemDefinition.Weapon(6f, 1.6f) else null } })
        d.weapon()?.let { weapon ->
            list += AssetProperty("damage", "Урон", "Оружие", AssetPropertyType.FLOAT, { weapon.damage() },
                { v -> update { this.weapon = ItemDefinition.Weapon((v as Number).toFloat(), weapon.speed()) } }, min = 0.0, max = 1000.0, hint = "полный урон, как в подсказке меча")
            list += AssetProperty("speed", "Скорость атаки", "Оружие", AssetPropertyType.FLOAT, { weapon.speed() },
                { v -> update { this.weapon = ItemDefinition.Weapon(weapon.damage(), (v as Number).toFloat()) } }, min = 0.1, max = 20.0, hint = "ударов в секунду: меч 1.6, топор 0.8–1.0")
        }
        list += AssetProperty("durability", "Прочность", "Прочность", AssetPropertyType.INT, { d.durability() },
            { v -> update { durability = (v as Number).toInt() } }, min = 0.0, max = 100000.0, hint = "0 — не ломается")
        list += AssetProperty("enchantability", "Зачаровываемость", "Прочность", AssetPropertyType.INT, { d.enchantability() },
            { v -> update { enchantability = (v as Number).toInt() } }, min = 0.0, max = 50.0, hint = "железо 14, алмаз 10, золото 22")

        list += AssetProperty("toolOn", "Инструмент", "Инструмент", AssetPropertyType.BOOL, { d.tool() != null },
            { v -> update { tool = if (v as Boolean) ItemDefinition.Tool(listOf("pickaxe"), "iron", 6f) else null } })
        d.tool()?.let { tool ->
            for (type in ItemDefinition.TOOL_TYPES) {
                list += AssetProperty("tool_$type", TOOL_TITLES[type] ?: type, "Инструмент", AssetPropertyType.BOOL, { type in tool.types() }, { v ->
                    update {
                        val types = tool.types().toMutableList()
                        if (v as Boolean) { if (type !in types) types += type } else types.remove(type)
                        this.tool = ItemDefinition.Tool(types, tool.tier(), tool.speed())
                    }
                })
            }
            list += AssetProperty("tier", "Уровень", "Инструмент", AssetPropertyType.CHOICE, { tool.tier() },
                { v -> update { this.tool = ItemDefinition.Tool(tool.types(), v as String, tool.speed()) } },
                choices = ItemDefinition.TIERS, choiceLabel = { TIER_TITLES[it] ?: it }, hint = "какие блоки дают дроп: алмаз нужен для обсидиана")
            list += AssetProperty("miningSpeed", "Скорость копания", "Инструмент", AssetPropertyType.FLOAT, { tool.speed() },
                { v -> update { this.tool = ItemDefinition.Tool(tool.types(), tool.tier(), (v as Number).toFloat()) } }, min = 0.0, max = 100.0, hint = "железо 6, алмаз 8, золото 12")
        }

        list += AssetProperty("foodOn", "Еда", "Еда", AssetPropertyType.BOOL, { d.food() != null },
            { v -> update { food = if (v as Boolean) ItemDefinition.Food(4, 0.3f, false, false, false, listOf()) else null } })
        d.food()?.let { food ->
            fun put(block: (ItemDefinition.Food) -> ItemDefinition.Food) = update { this.food = block(food) }
            list += AssetProperty("nutrition", "Сытость", "Еда", AssetPropertyType.INT, { food.nutrition() },
                { v -> put { ItemDefinition.Food((v as Number).toInt(), it.saturation(), it.always(), it.fast(), it.drink(), it.effects()) } }, min = 0.0, max = 20.0, hint = "половинки окорочков: хлеб 5, стейк 8")
            list += AssetProperty("saturation", "Насыщение", "Еда", AssetPropertyType.FLOAT, { food.saturation() },
                { v -> put { ItemDefinition.Food(it.nutrition(), (v as Number).toFloat(), it.always(), it.fast(), it.drink(), it.effects()) } }, min = 0.0, max = 2.0, hint = "множитель: хлеб 0.6, стейк 0.8")
            list += AssetProperty("always", "Можно есть сытым", "Еда", AssetPropertyType.BOOL, { food.always() },
                { v -> put { ItemDefinition.Food(it.nutrition(), it.saturation(), v as Boolean, it.fast(), it.drink(), it.effects()) } })
            list += AssetProperty("fast", "Быстро", "Еда", AssetPropertyType.BOOL, { food.fast() },
                { v -> put { ItemDefinition.Food(it.nutrition(), it.saturation(), it.always(), v as Boolean, it.drink(), it.effects()) } })
            list += AssetProperty("drink", "Пить, а не есть", "Еда", AssetPropertyType.BOOL, { food.drink() },
                { v -> put { ItemDefinition.Food(it.nutrition(), it.saturation(), it.always(), it.fast(), v as Boolean, it.effects()) } })
            val effect = food.effects().firstOrNull()
            fun putEffect(block: (ItemDefinition.FoodEffect) -> ItemDefinition.FoodEffect?) = put {
                val current = it.effects().firstOrNull() ?: ItemDefinition.FoodEffect("minecraft:regeneration", 5, 0, 1f)
                ItemDefinition.Food(it.nutrition(), it.saturation(), it.always(), it.fast(), it.drink(), listOfNotNull(block(current)))
            }
            list += AssetProperty("effect", "Эффект", "Еда", AssetPropertyType.STRING, { effect?.effect() ?: "" },
                { v -> putEffect { e -> (v as String).trim().takeIf { it.isNotEmpty() }?.let { ItemDefinition.FoodEffect(it, e.seconds(), e.amplifier(), e.chance()) } } },
                hint = "id эффекта, например minecraft:speed; пусто — без эффекта")
            if (effect != null) {
                list += AssetProperty("effectSeconds", "Длительность, с", "Еда", AssetPropertyType.INT, { effect.seconds() },
                    { v -> putEffect { ItemDefinition.FoodEffect(it.effect(), (v as Number).toInt(), it.amplifier(), it.chance()) } }, min = 1.0, max = 3600.0)
                list += AssetProperty("effectLevel", "Уровень эффекта", "Еда", AssetPropertyType.INT, { effect.amplifier() + 1 },
                    { v -> putEffect { ItemDefinition.FoodEffect(it.effect(), it.seconds(), (v as Number).toInt() - 1, it.chance()) } }, min = 1.0, max = 10.0)
                list += AssetProperty("effectChance", "Шанс", "Еда", AssetPropertyType.FLOAT, { effect.chance() },
                    { v -> putEffect { ItemDefinition.FoodEffect(it.effect(), it.seconds(), it.amplifier(), (v as Number).toFloat()) } }, min = 0.0, max = 1.0)
            }
        }

        d.armor()?.let { armor ->
            fun put(block: (ItemDefinition.Armor) -> ItemDefinition.Armor) = update { this.armor = block(armor) }
            list += AssetProperty("defense", "Защита", "Броня", AssetPropertyType.INT, { armor.defense() },
                { v -> put { ItemDefinition.Armor((v as Number).toInt(), it.toughness(), it.knockbackResistance(), it.texture()) } }, min = 0.0, max = 30.0, hint = "железный нагрудник 6, алмазный 8")
            list += AssetProperty("toughness", "Твёрдость", "Броня", AssetPropertyType.FLOAT, { armor.toughness() },
                { v -> put { ItemDefinition.Armor(it.defense(), (v as Number).toFloat(), it.knockbackResistance(), it.texture()) } }, min = 0.0, max = 20.0, hint = "алмаз 2, незерит 3")
            list += AssetProperty("knockback", "Сопр. отбрасыванию", "Броня", AssetPropertyType.FLOAT, { armor.knockbackResistance() },
                { v -> put { ItemDefinition.Armor(it.defense(), it.toughness(), (v as Number).toFloat(), it.texture()) } }, min = 0.0, max = 1.0)
            list += AssetProperty("armorTexture", "Текстура брони", "Броня", AssetPropertyType.STRING, { armor.texture() },
                { v -> put { ItemDefinition.Armor(it.defense(), it.toughness(), it.knockbackResistance(), (v as String).trim()) } },
                hint = "ns:имя → textures/models/armor/имя_layer_1.png (поножи — _layer_2)",
                path = com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind.ARMOR)
        }

        if (d.usesModel()) {
            for (context in ItemDefinition.CONTEXTS) {
                val group = "Отображение: ${CONTEXT_TITLES[context] ?: context}"
                val display = d.displayFor(context)
                val parts = listOf("offset" to "Сдвиг", "rotation" to "Поворот", "scale" to "Масштаб")
                for ((field, title) in parts) {
                    for ((axisIndex, axis) in listOf("X", "Y", "Z").withIndex()) {
                        list += AssetProperty("display_${context}_${field}_$axis", "$title $axis", group, AssetPropertyType.FLOAT, {
                            when (field) {
                                "offset" -> display.offset()[axisIndex]
                                "rotation" -> display.rotation()[axisIndex]
                                else -> display.scale()[axisIndex]
                            }
                        }, { v ->
                            update {
                                val current = this.display[context] ?: ItemDefinition.Display.IDENTITY
                                val offset = current.offset().copyOf()
                                val rotation = current.rotation().copyOf()
                                val scale = current.scale().copyOf()
                                val value = (v as Number).toFloat()
                                when (field) {
                                    "offset" -> offset[axisIndex] = value
                                    "rotation" -> rotation[axisIndex] = value
                                    else -> scale[axisIndex] = value
                                }
                                this.display[context] = ItemDefinition.Display(offset, rotation, scale)
                            }
                        }, hint = if (field == "offset") "в пикселях (1/16 блока)" else null)
                    }
                }
            }
        }
        return list
    }

    private fun ItemEdit.applyKind(value: String) {
        kind = value
        if (value.startsWith("armor_")) {
            if (armor == null) armor = ItemDefinition.Armor(2, 0f, 0f, "${itemId.namespace}:${itemId.path}")
            stack = 1
            if (durability <= 0) durability = 165
        } else {
            armor = null
        }
    }

    override fun info(): List<Pair<String, String>> = listOf(
        "ID" to itemId.toString(),
        "Состояние" to when {
            !registered -> "новый — нужен перезапуск"
            needsRestart -> "тип изменён — нужен перезапуск"
            else -> "зарегистрирован, изменения применяются сразу"
        },
        "Файл" to "data/${entry.id.namespace}/${entry.id.path}",
        "Логика" to "data/${scriptFileId.namespace}/${scriptFileId.path}",
    )

    companion object {
        private val drafts = HashMap<ResourceLocation, ItemDefinition>()

        fun putDraft(fileId: ResourceLocation, definition: ItemDefinition) {
            drafts[fileId] = definition
        }

        val RARITY_TITLES = mapOf("common" to "Обычный", "uncommon" to "Необычный", "rare" to "Редкий", "epic" to "Эпический")
        val KIND_TITLES = mapOf(
            "item" to "Обычный предмет", "armor_head" to "Шлем", "armor_chest" to "Нагрудник",
            "armor_legs" to "Поножи", "armor_feet" to "Ботинки",
        )
        val TOOL_TITLES = mapOf("pickaxe" to "Кирка", "axe" to "Топор", "shovel" to "Лопата", "hoe" to "Мотыга", "sword" to "Меч (паутина)")
        val TIER_TITLES = mapOf(
            "wood" to "Дерево", "stone" to "Камень", "iron" to "Железо", "gold" to "Золото",
            "diamond" to "Алмаз", "netherite" to "Незерит",
        )
        val CONTEXT_TITLES = mapOf(
            "gui" to "Инвентарь", "ground" to "На земле", "fixed" to "Рамка", "third_person" to "В руке (3-е лицо)",
            "first_person" to "1-е лицо", "head" to "На голове",
        )
    }
}

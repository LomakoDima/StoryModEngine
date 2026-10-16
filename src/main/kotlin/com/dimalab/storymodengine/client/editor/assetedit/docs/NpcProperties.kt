package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.common.container.TradeDefinitionRegistry
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates
import com.dimalab.storymodengine.common.model.ModelRegistry
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import com.dimalab.storymodengine.common.shop.ShopDefinitionRegistry
import net.minecraft.resources.ResourceLocation

object NpcProperties {

    val MODE_TITLES = mapOf("passive" to "Мирный (даёт сдачи)", "hostile" to "Враждебный к игрокам", "stationary" to "Стоит на месте")
    val HITBOX_TITLES = mapOf("pushable" to "Толкается", "solid" to "Твёрдый", "ghost" to "Призрак (без коллизий)")
    val ANIMATION_MODE_TITLES = mapOf("loop" to "Повтор", "once" to "Один раз", "freeze" to "Застыть на последнем кадре")
    val ACTION_TITLES = mapOf(
        "none" to "Ничего", "dialogue" to "Диалог", "shop" to "Магазин", "trade" to "Обмен",
        "inventory" to "Инвентарь NPC", "flow" to "Сценарий (flow)", "script" to "Логика .sme",
    )
    val SLOT_TITLES = mapOf(
        "head" to "Голова", "chest" to "Грудь", "legs" to "Ноги", "feet" to "Ступни",
        "mainhand" to "Правая рука", "offhand" to "Левая рука",
    )

    fun build(document: NpcDocument): List<AssetProperty> {
        val list = ArrayList<AssetProperty>()
        if (document is NpcInstanceDocument) {
            val templates = listOf("") + templateIds().map { it.toString() }
            list += AssetProperty(
                "template", "Шаблон", "Шаблон", AssetPropertyType.CHOICE,
                { document.templateId?.toString() ?: "" },
                { v -> document.chooseTemplate((v as String).takeIf { it.isNotEmpty() }?.let { ResourceLocation.tryParse(it) }) },
                choices = templates, choiceLabel = { if (it.isEmpty()) "не выбран" else it },
                hint = "значения шаблона наследуются; изменённые здесь поля становятся override этого NPC",
            )
        }

        val a = "Внешность"
        list += document.prop("appearance.displayName", "Имя", a, AssetPropertyType.STRING)
        list += document.prop("appearance.nameVisible", "Показывать имя", a, AssetPropertyType.BOOL)
        list += document.prop("appearance.model", "Модель", a, AssetPropertyType.CHOICE, choices = modelChoices(document.string("appearance.model")),
            hint = "модель из «Модели SME»")
        list += document.prop("appearance.skin", "Скин", a, AssetPropertyType.STRING, hint = "ник или UUID игрока, чей скин надеть; пусто — текстура модели")
        val clips = clipChoices(document.string("appearance.model"), document.string("appearance.animation"))
        list += document.prop("appearance.animation", "Анимация", a, AssetPropertyType.CHOICE, choices = clips,
            choiceLabel = { if (it.isEmpty()) "контроллер модели" else it }, hint = "клип поверх контроллера; пусто — обычные ходьба и стойка")
        list += document.prop("appearance.animationMode", "Режим клипа", a, AssetPropertyType.CHOICE, choices = NpcTemplate.ANIMATION_MODES,
            choiceLabel = { ANIMATION_MODE_TITLES[it] ?: it })
        list += document.prop("appearance.glowing", "Подсветка", a, AssetPropertyType.BOOL)

        val b = "Тело"
        list += document.prop("appearance.scale", "Масштаб", b, AssetPropertyType.FLOAT, 0.1, 8.0, hint = "размер модели и хитбокса")
        list += document.prop("appearance.bodyWidth", "Ширина тела", b, AssetPropertyType.FLOAT, -1.0, 4.0, hint = "−1 — по модели")
        list += document.prop("appearance.hitbox", "Хитбокс", b, AssetPropertyType.CHOICE, choices = NpcTemplate.HITBOXES, choiceLabel = { HITBOX_TITLES[it] ?: it })

        val s = "Статы"
        list += document.prop("stats.health", "Здоровье", s, AssetPropertyType.FLOAT, 1.0, 100000.0, hint = "максимум здоровья; 20 — как у игрока")
        list += document.prop("stats.invulnerable", "Неуязвимый", s, AssetPropertyType.BOOL)
        list += document.prop("stats.silent", "Без звуков", s, AssetPropertyType.BOOL)
        list += document.prop("stats.noGravity", "Без гравитации", s, AssetPropertyType.BOOL)

        list += document.prop("behavior.mode", "Режим", "Поведение", AssetPropertyType.CHOICE, choices = NpcTemplate.MODES, choiceLabel = { MODE_TITLES[it] ?: it })

        val look = "ИИ: смотреть на игрока"
        list += document.prop("behavior.lookAtPlayer.enabled", "Включено", look, AssetPropertyType.BOOL)
        if (document.bool("behavior.lookAtPlayer.enabled")) {
            list += document.prop("behavior.lookAtPlayer.range", "Дальность", look, AssetPropertyType.FLOAT, 1.0, 64.0)
        }
        val wander = "ИИ: прогулка"
        list += document.prop("behavior.wander.enabled", "Включено", wander, AssetPropertyType.BOOL)
        if (document.bool("behavior.wander.enabled")) {
            list += document.prop("behavior.wander.speed", "Скорость", wander, AssetPropertyType.FLOAT, 0.1, 4.0)
            list += document.prop("behavior.wander.radius", "Радиус от дома", wander, AssetPropertyType.FLOAT, 0.0, 128.0, hint = "0 — без ограничения")
        }
        val patrol = "ИИ: патруль"
        list += document.prop("behavior.patrol.enabled", "Включено", patrol, AssetPropertyType.BOOL, hint = "точки — в разделе «Патруль: точки» ниже")
        if (document.bool("behavior.patrol.enabled")) {
            list += document.prop("behavior.patrol.loop", "По кругу", patrol, AssetPropertyType.BOOL)
            list += document.prop("behavior.patrol.speed", "Скорость", patrol, AssetPropertyType.FLOAT, 0.1, 4.0)
        }
        val attack = "ИИ: атаковать монстров"
        list += document.prop("behavior.attackMonsters.enabled", "Включено", attack, AssetPropertyType.BOOL)
        if (document.bool("behavior.attackMonsters.enabled")) {
            list += document.prop("behavior.attackMonsters.range", "Дальность", attack, AssetPropertyType.FLOAT, 1.0, 64.0)
        }
        val loot = "ИИ: подбирать предметы"
        list += document.prop("behavior.pickupLoot.enabled", "Включено", loot, AssetPropertyType.BOOL)
        if (document.bool("behavior.pickupLoot.enabled")) {
            list += document.prop("behavior.pickupLoot.radius", "Радиус", loot, AssetPropertyType.FLOAT, 1.0, 64.0)
            list += document.prop("behavior.pickupLoot.item", "Только предмет", loot, AssetPropertyType.STRING, hint = "id предмета; пусто — всё подряд")
        }
        val home = "ИИ: держаться дома"
        list += document.prop("behavior.stayHome.enabled", "Включено", home, AssetPropertyType.BOOL, hint = "дом — точка, где NPC появился")
        if (document.bool("behavior.stayHome.enabled")) {
            list += document.prop("behavior.stayHome.radius", "Радиус", home, AssetPropertyType.FLOAT, 1.0, 256.0)
        }

        list += document.prop("equipment.combatWeapon", "Оружие в бою", "Экипировка", AssetPropertyType.STRING,
            hint = "id предмета, который NPC берёт в руку, когда нападает; пусто — то, что в руке")
        list += document.prop("inventory.size", "Слотов инвентаря", "Инвентарь", AssetPropertyType.INT, 0.0, NpcTemplate.MAX_INVENTORY.toDouble())

        val i = "Взаимодействие"
        for ((key, label) in listOf("onInteract" to "ПКМ", "onShiftInteract" to "Shift + ПКМ")) {
            val type = document.string("interaction.$key.type")
            list += document.prop("interaction.$key.type", label, i, AssetPropertyType.CHOICE, choices = NpcTemplate.ACTION_TYPES,
                choiceLabel = { ACTION_TITLES[it] ?: it },
                hint = if (key == "onShiftInteract") "«Ничего» — как обычный ПКМ" else null)
            val targets = targetChoices(type, document.string("interaction.$key.target"))
            when {
                type == "none" || type == "inventory" || type == "script" -> {
                }
                targets != null -> list += document.prop("interaction.$key.target", "$label: цель", i, AssetPropertyType.CHOICE, choices = targets,
                    choiceLabel = { it.ifEmpty { "не выбрано" } })
                else -> list += document.prop("interaction.$key.target", "$label: цель", i, AssetPropertyType.STRING,
                    hint = if (type == "flow") "id сценария, например storymodengine:my_flow" else null)
            }
        }
        return list
    }

    fun templateIds(): List<ResourceLocation> {
        val ids = java.util.TreeSet<ResourceLocation>(compareBy { it.toString() })
        NpcTemplates.all().mapTo(ids) { it.id() }
        for (file in ProjectPack.listData(NpcTemplates.FOLDER)) NpcTemplates.idOfFile(file)?.let { ids += it }
        return ids.toList()
    }

    private fun modelChoices(current: String): List<String> {
        val names = ModelRegistry.knownIds()
            .map { it.path.substringAfterLast('/').removeSuffix(".gltf").removeSuffix(".glb") }
            .toSortedSet()
        if (current.isNotEmpty()) names += current
        return names.toList()
    }

    fun clips(model: String): List<String> =
        ModelPhysics.resolve(model)?.animations()?.map { it.name() }?.sorted().orEmpty()

    private fun clipChoices(model: String, current: String): List<String> {
        val names = linkedSetOf("")
        names += clips(model)
        if (current.isNotEmpty()) names += current
        return names.toList()
    }

    private fun targetChoices(type: String, current: String): List<String>? {
        val ids: Collection<String> = when (type) {
            "dialogue" -> DialogueRegistry.ids().map { it.toString() }
            "shop" -> ShopDefinitionRegistry.all().keys
            "trade" -> TradeDefinitionRegistry.names()
            else -> return null
        }
        if (ids.isEmpty()) return null
        val result = linkedSetOf("")
        result += ids.sorted()
        if (current.isNotEmpty()) result += current
        return result.toList()
    }
}

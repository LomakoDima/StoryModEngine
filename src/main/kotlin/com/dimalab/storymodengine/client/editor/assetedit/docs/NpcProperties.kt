package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetPathKind
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.AssetPropertyType
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.common.container.TradeDefinitionRegistry
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates
import com.dimalab.storymodengine.common.model.physics.ModelPhysics
import com.dimalab.storymodengine.common.shop.ShopDefinitionRegistry
import net.minecraft.resources.ResourceLocation

class NpcParam(val path: String, val label: String, val min: Double, val max: Double, val decimals: Int, val hint: String? = null)

class NpcBehaviorKind(val key: String, val title: String, val description: String, val params: List<NpcParam>) {
    val enabledPath: String get() = "behavior.$key.enabled"
}

object NpcProperties {

    val MODE_TITLES = mapOf("passive" to "Мирный", "hostile" to "Враждебный", "stationary" to "Стоит на месте")
    val MODE_HINTS = mapOf(
        "passive" to "Не нападает первым, но даёт сдачи, если его ударить",
        "hostile" to "Нападает на игроков, которых видит",
        "stationary" to "Не двигается с места и не дерётся",
    )
    val HITBOX_TITLES = mapOf("pushable" to "Толкается", "solid" to "Твёрдый", "ghost" to "Призрак (без коллизий)")
    val ANIMATION_MODE_TITLES = mapOf("loop" to "Повтор", "once" to "Один раз", "freeze" to "Застыть на последнем кадре")
    val ACTION_TITLES = mapOf(
        "none" to "Нет быстрого действия", "dialogue" to "Начать диалог", "shop" to "Открыть магазин", "trade" to "Открыть обмен",
        "inventory" to "Открыть инвентарь NPC", "flow" to "Запустить последовательность", "script" to "Нет быстрого действия",
    )
    val QUICK_ACTIONS = listOf("none", "dialogue", "shop", "trade", "inventory", "flow")
    val SLOT_TITLES = mapOf(
        "head" to "Голова", "chest" to "Грудь", "legs" to "Ноги", "feet" to "Ступни",
        "mainhand" to "Правая рука", "offhand" to "Левая рука",
    )

    val BEHAVIORS = listOf(
        NpcBehaviorKind("lookAtPlayer", "Смотрит на игрока", "Поворачивает голову к ближайшему игроку", listOf(
            NpcParam("behavior.lookAtPlayer.range", "Дальность, блоков", 1.0, 64.0, 1),
        )),
        NpcBehaviorKind("wander", "Гуляет", "Бродит рядом с местом, где появился", listOf(
            NpcParam("behavior.wander.speed", "Скорость", 0.1, 4.0, 2, "1 — обычный шаг"),
            NpcParam("behavior.wander.radius", "Радиус от дома, блоков", 0.0, 128.0, 1, "0 — без ограничения"),
        )),
        NpcBehaviorKind("patrol", "Патрулирует", "Ходит по точкам маршрута", listOf(
            NpcParam("behavior.patrol.speed", "Скорость", 0.1, 4.0, 2, "1 — обычный шаг"),
        )),
        NpcBehaviorKind("attackMonsters", "Бьёт монстров", "Нападает на враждебных мобов поблизости", listOf(
            NpcParam("behavior.attackMonsters.range", "Дальность, блоков", 1.0, 64.0, 1),
        )),
        NpcBehaviorKind("pickupLoot", "Подбирает предметы", "Собирает лежащие рядом предметы в свой инвентарь", listOf(
            NpcParam("behavior.pickupLoot.radius", "Радиус, блоков", 1.0, 64.0, 1),
        )),
        NpcBehaviorKind("stayHome", "Держится дома", "Не уходит далеко от места, где появился", listOf(
            NpcParam("behavior.stayHome.radius", "Радиус, блоков", 1.0, 256.0, 1),
        )),
    )

    private val LABELS: Map<String, String> by lazy {
        val out = LinkedHashMap<String, String>()
        for (kind in BEHAVIORS) {
            out[kind.enabledPath] = "Поведение · ${kind.title}"
            for (param in kind.params) out[param.path] = "${kind.title} · ${param.label}"
        }
        out["behavior.mode"] = "Поведение · Характер"
        out["behavior.patrol.points"] = "Патруль · Точки маршрута"
        out["behavior.patrol.loop"] = "Патруль · По кругу"
        out["behavior.pickupLoot.item"] = "Подбирает предметы · Только предмет"
        out["stats.attributes"] = "Характеристики · Атрибуты"
        out["inventory.items"] = "Инвентарь · Стартовые предметы"
        out["interaction.onInteract.type"] = "ПКМ · Быстрое действие"
        out["interaction.onInteract.target"] = "ПКМ · Цель"
        out["interaction.onShiftInteract.type"] = "Shift + ПКМ · Быстрое действие"
        out["interaction.onShiftInteract.target"] = "Shift + ПКМ · Цель"
        for ((slot, title) in SLOT_TITLES) out["equipment.$slot"] = "Экипировка · $title"
        out
    }

    fun label(document: NpcDocument, path: String): String {
        LABELS[path]?.let { return it }
        val property = build(document, null).firstOrNull { it.key == path }
        return if (property != null) "${property.group} · ${property.label}" else path
    }

    fun sectionOf(path: String): NpcSection = NpcSection.entries.firstOrNull { it.owns(path) } ?: NpcSection.OVERVIEW

    fun build(document: NpcDocument, section: NpcSection?): List<AssetProperty> {
        val list = ArrayList<AssetProperty>()
        fun wants(target: NpcSection) = section == null || section == target

        if (wants(NpcSection.OVERVIEW) && document is NpcInstanceDocument) {
            val templates = listOf("") + templateIds().map { it.toString() }
            list += AssetProperty(
                "template", "Шаблон", "Шаблон", AssetPropertyType.CHOICE,
                { document.templateId?.toString() ?: "" },
                { v -> document.chooseTemplate((v as String).takeIf { it.isNotEmpty() }?.let { ResourceLocation.tryParse(it) }) },
                choices = templates, choiceLabel = { if (it.isEmpty()) "не выбран" else it },
                hint = "значения шаблона наследуются; изменённые здесь поля становятся отличиями этого NPC",
            )
        }

        if (wants(NpcSection.APPEARANCE)) {
            val a = "Внешность"
            list += document.prop("appearance.displayName", "Имя", a, AssetPropertyType.STRING, hint = "как NPC называется в игре")
            list += document.prop("appearance.nameVisible", "Показывать имя над головой", a, AssetPropertyType.BOOL)
            list += document.prop("appearance.model", "Модель", a, AssetPropertyType.STRING, hint = "модель из «Модели SME»", pathKind = AssetPathKind.MODEL)
            list += document.prop("appearance.skin", "Скин", a, AssetPropertyType.STRING, hint = "ник или UUID игрока, чей скин надеть; пусто — текстура модели")
            list += document.prop("appearance.glowing", "Подсветка контура", a, AssetPropertyType.BOOL)

            val b = "Тело"
            list += document.prop("appearance.scale", "Масштаб", b, AssetPropertyType.FLOAT, 0.1, 8.0, hint = "размер модели и хитбокса; 1 — как в файле модели")
            list += document.prop("appearance.bodyWidth", "Ширина тела", b, AssetPropertyType.FLOAT, -1.0, 4.0, hint = "−1 — взять из модели")
            list += document.prop("appearance.hitbox", "Столкновения", b, AssetPropertyType.CHOICE, choices = NpcTemplate.HITBOXES, choiceLabel = { HITBOX_TITLES[it] ?: it })

            val c = "Анимация"
            val clips = clipChoices(document.string("appearance.model"), document.string("appearance.animation"))
            list += document.prop("appearance.animation", "Постоянный клип", c, AssetPropertyType.CHOICE, choices = clips,
                choiceLabel = { if (it.isEmpty()) "нет — обычные ходьба и стойка" else it }, hint = "клип играет поверх обычных движений; выбрать можно и в ленте клипов под превью")
            if (document.string("appearance.animation").isNotEmpty()) {
                list += document.prop("appearance.animationMode", "Как играть", c, AssetPropertyType.CHOICE, choices = NpcTemplate.ANIMATION_MODES,
                    choiceLabel = { ANIMATION_MODE_TITLES[it] ?: it })
            }
        }

        if (wants(NpcSection.STATS)) {
            val s = "Живучесть"
            list += document.prop("stats.health", "Здоровье", s, AssetPropertyType.FLOAT, 1.0, 100000.0, hint = "максимум здоровья; 20 — как у игрока")
            list += document.prop("stats.invulnerable", "Неуязвимый", s, AssetPropertyType.BOOL)
            val o = "Особенности"
            list += document.prop("stats.silent", "Без звуков", o, AssetPropertyType.BOOL)
            list += document.prop("stats.noGravity", "Без гравитации", o, AssetPropertyType.BOOL)
        }

        if (section == null) {
            val b = "Поведение"
            list += document.prop("behavior.mode", "Характер", b, AssetPropertyType.CHOICE, choices = NpcTemplate.MODES, choiceLabel = { MODE_TITLES[it] ?: it })
            for (kind in BEHAVIORS) {
                list += document.prop(kind.enabledPath, kind.title, b, AssetPropertyType.BOOL, hint = kind.description)
                for (param in kind.params) {
                    list += document.prop(param.path, "${kind.title}: ${param.label}", b, AssetPropertyType.FLOAT, param.min, param.max, hint = param.hint)
                }
            }
            val i = "Взаимодействия"
            for ((key, label) in listOf("onInteract" to "ПКМ", "onShiftInteract" to "Shift + ПКМ")) {
                list += document.prop("interaction.$key.type", label, i, AssetPropertyType.CHOICE, choices = QUICK_ACTIONS, choiceLabel = { ACTION_TITLES[it] ?: it })
            }
        }

        if (wants(NpcSection.INVENTORY)) {
            list += document.prop("equipment.combatWeapon", "Оружие в бою", "Бой", AssetPropertyType.STRING,
                hint = "id предмета, который NPC берёт в руку, когда нападает; пусто — то, что уже в руке")
            list += document.prop("inventory.size", "Слотов", "Инвентарь", AssetPropertyType.INT, 0.0, NpcTemplate.MAX_INVENTORY.toDouble(),
                hint = "0 — у NPC нет инвентаря; до ${NpcTemplate.MAX_INVENTORY}")
        }
        return list
    }

    fun templateIds(): List<ResourceLocation> {
        val ids = java.util.TreeSet<ResourceLocation>(compareBy { it.toString() })
        NpcTemplates.all().mapTo(ids) { it.id() }
        for (file in ProjectPack.listData(NpcTemplates.FOLDER)) NpcTemplates.idOfFile(file)?.let { ids += it }
        return ids.toList()
    }

    fun clips(model: String): List<String> =
        ModelPhysics.resolve(model)?.animations()?.map { it.name() }?.sorted().orEmpty()

    fun modelKnown(model: String): Boolean = model.isBlank() || model == "player_model" || ModelPhysics.resolve(model) != null

    private fun clipChoices(model: String, current: String): List<String> {
        val names = linkedSetOf("")
        names += clips(model)
        if (current.isNotEmpty()) names += current
        return names.toList()
    }

    fun targetChoices(type: String, current: String): List<String>? {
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

    fun targetKnown(type: String, target: String): Boolean {
        if (target.isBlank()) return false
        val ids: Collection<String> = when (type) {
            "dialogue" -> DialogueRegistry.ids().flatMap { listOf(it.toString(), it.path) }
            "shop" -> ShopDefinitionRegistry.all().keys
            "trade" -> TradeDefinitionRegistry.names()
            else -> return true
        }
        return ids.isEmpty() || target in ids
    }
}

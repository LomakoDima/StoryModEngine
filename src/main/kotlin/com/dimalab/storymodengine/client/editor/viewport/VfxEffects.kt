package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.common.actor.ActorKind
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation

object VfxEffects {

    private val TITLES = mapOf(
        "fire" to "Огонь", "sparks" to "Искры", "magic_aura" to "Магическая аура", "explosion" to "Взрыв",
        "dome" to "Купол", "vision_cone" to "Конус обзора", "stress" to "Стресс-тест", "stress_10k" to "Стресс-тест 10к", "test_effect" to "Фонтан",
        "rain" to "Дождь", "snow" to "Снег", "falling_leaves" to "Листопад", "dust_motes" to "Пылинки", "fireflies" to "Светлячки",
        "chimney_smoke" to "Дым из трубы", "embers" to "Угольки", "magic_swirl" to "Магический вихрь", "heal" to "Лечение",
        "teleport" to "Телепорт", "blood" to "Кровь", "water_splash" to "Всплеск воды", "portal_vortex" to "Портал",
        "electric_arc" to "Электричество", "poison_cloud" to "Ядовитое облако", "level_up" to "Новый уровень",
        "summon_circle" to "Круг призыва", "soul_absorb" to "Поглощение душ", "bubbles" to "Пузыри", "sandstorm" to "Песчаная буря",
        "ambient_sparkle" to "Искорки", "expression_demo" to "Демо выражений", "block_marker" to "Маркер блока",
        "orbital_beam" to "Орбитальный луч", "black_hole" to "Чёрная дыра", "fire_tornado" to "Огненный торнадо",
        "meteor_strike" to "Падение метеорита", "spiral_galaxy" to "Спиральная галактика", "hologram" to "Голограмма", "lightning" to "Молния", "nuclear_explosion" to "Атомный взрыв", "thick_smoke" to "Густой дым",
        "hand_flame" to "Пламя в руке", "burning_npc" to "Горящий NPC", "sword_trail" to "След меча", "magic_missile" to "Магическая стрела", "laser" to "Лазер", "chain_beam" to "Цепная молния", "rock_burst" to "Камнепад", "coins" to "Монеты", "leaf_storm" to "Листопад (ветер мира)", "shield_hits" to "Щит",
    )

    fun ids(): List<ResourceLocation> = VfxRegistry.ids().sortedBy { it.toString() }

    fun title(id: ResourceLocation): String = TITLES[id.path] ?: id.path.substringAfterLast('/').replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun placeItem(id: ResourceLocation): PlaceItem =
        PlaceItem(ActorKind.VFX.id(), id.toString(), title(id), ActorKind.VFX.icon(), ActorKind.VFX.color(), id.toString())

    fun placeItems(): List<PlaceItem> = ids().map { placeItem(it) }

    fun propsFor(effect: String): CompoundTag = ActorKind.VFX.defaults().also { it.putString("effect", effect) }
}

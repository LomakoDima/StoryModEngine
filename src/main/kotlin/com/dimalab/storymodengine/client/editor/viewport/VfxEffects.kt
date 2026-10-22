package com.dimalab.storymodengine.client.editor.viewport

import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.common.actor.ActorKind
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation

object VfxEffects {

    private val TITLES = mapOf(
        "sparks" to "Искры", "explosion" to "Взрыв", "dome" to "Купол",
        "rain" to "Дождь", "snow" to "Снег", "falling_leaves" to "Листопад",
        "dust_motes" to "Пылинки", "embers" to "Угольки", "magic_swirl" to "Магический вихрь",
        "heal" to "Лечение", "teleport" to "Телепорт", "water_splash" to "Всплеск воды",
        "poison_cloud" to "Ядовитое облако", "level_up" to "Новый уровень", "summon_circle" to "Круг призыва",
        "sandstorm" to "Песчаная буря", "ambient_sparkle" to "Искорки", "fire_tornado" to "Огненный торнадо",
        "meteor_strike" to "Падение метеорита", "thick_smoke" to "Густой дым", "burning_npc" to "Горящий NPC",
        "chain_beam" to "Цепная молния", "coins" to "Монеты", "leaf_storm" to "Листопад (ветер мира)",
        "shield_hits" to "Щит",
    )

    fun ids(): List<ResourceLocation> = VfxRegistry.ids().sortedBy { it.toString() }

    fun title(id: ResourceLocation): String = TITLES[id.path] ?: id.path.substringAfterLast('/').replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun placeItem(id: ResourceLocation): PlaceItem =
        PlaceItem(ActorKind.VFX.id(), id.toString(), title(id), ActorKind.VFX.icon(), ActorKind.VFX.color(), id.toString())

    fun placeItems(): List<PlaceItem> = ids().map { placeItem(it) }

    fun propsFor(effect: String): CompoundTag = ActorKind.VFX.defaults().also { it.putString("effect", effect) }
}

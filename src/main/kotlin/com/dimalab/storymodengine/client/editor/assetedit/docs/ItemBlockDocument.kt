package com.dimalab.storymodengine.client.editor.assetedit.docs

import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import net.minecraft.client.Minecraft
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.level.block.Block
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

class ItemBlockDocument(entry: AssetEntry) : AssetDocument(entry) {

    var item: Item? = null
        private set
    val block: Block? get() = (item as? BlockItem)?.block

    fun stack(): ItemStack = item?.let { ItemStack(it) } ?: ItemStack.EMPTY

    override fun read() {
        item = ForgeRegistries.ITEMS.getValue(entry.id) ?: throw IllegalStateException("Нет в реестре")
    }

    override fun properties(): List<AssetProperty> = emptyList()

    fun tooltip(): List<String> {
        val stack = stack()
        if (stack.isEmpty) return emptyList()
        return try {
            stack.getTooltipLines(Minecraft.getInstance().player, TooltipFlag.Default.ADVANCED).map { it.string }
        } catch (e: Exception) {
            listOf(stack.hoverName.string)
        }
    }

    fun tags(): List<String> {
        val current = item ?: return emptyList()
        val tags = current.builtInRegistryHolder().tags().map { "#${it.location()}" }.toList().toMutableList()
        block?.let { tags += it.builtInRegistryHolder().tags().map { tag -> "#${tag.location()} (блок)" }.toList() }
        return tags.sorted()
    }

    fun creativeTabs(): List<String> {
        val stack = stack()
        if (stack.isEmpty) return emptyList()
        return try {
            com.dimalab.storymodengine.client.creative.CreativeTabs.ensureContents()
            (BuiltInRegistries.CREATIVE_MODE_TAB + com.dimalab.storymodengine.client.creative.CreativeTabs.tabs().values).filter { tab ->
                tab.type == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY && tab.displayItems.any { ItemStack.isSameItem(it, stack) }
            }.map { it.displayName.string }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun blockStates(): List<Pair<String, String>> {
        val current = block ?: return emptyList()
        val default = current.defaultBlockState()
        return current.stateDefinition.properties.map { property ->
            val values = property.possibleValues.joinToString(", ") { value -> nameOf(property, value) }
            "${property.name} = ${nameOf(property, default.getValue(property))}" to values
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Comparable<T>> nameOf(property: net.minecraft.world.level.block.state.properties.Property<T>, value: Any): String =
        property.getName(value as T)

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        val current = item ?: return lines
        val stack = stack()
        lines += "Название" to stack.hoverName.string
        lines += "Стак" to stack.maxStackSize.toString()
        lines += "Редкость" to stack.rarity.name.lowercase(Locale.ROOT)
        if (stack.isDamageableItem) lines += "Прочность" to stack.maxDamage.toString()
        current.getFoodProperties(stack, null)?.let { food ->
            lines += "Сытость" to "${food.nutrition} · насыщение ${String.format(Locale.ROOT, "%.1f", food.saturationModifier)}"
        }
        if (current.isFireResistant) lines += "Огнестойкий" to "да"
        block?.let { block ->
            val state = block.defaultBlockState()
            lines += "Твёрдость" to String.format(Locale.ROOT, "%.2f", block.defaultDestroyTime())
            lines += "Взрывоуст." to String.format(Locale.ROOT, "%.1f", block.explosionResistance)
            lines += "Свет" to state.lightEmission.toString()
            lines += "Звук" to (soundName(block) ?: "?")
            lines += "Трение" to String.format(Locale.ROOT, "%.2f", block.friction)
        }
        return lines
    }

    private fun soundName(block: Block): String? = try {
        block.defaultBlockState().soundType.breakSound.location.toString()
    } catch (e: Exception) {
        null
    }
}

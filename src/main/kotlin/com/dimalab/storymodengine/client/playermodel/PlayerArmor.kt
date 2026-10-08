package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.client.model.ModelRenderer.NodeOverride
import com.dimalab.storymodengine.common.model.ModelDefinition
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ArmorItem
import net.minecraft.world.item.DyeableLeatherItem
import net.minecraft.world.item.ItemStack
import net.minecraftforge.client.ForgeHooksClient
import java.util.Locale
import java.util.WeakHashMap

object PlayerArmor {

    private val NODES: Map<EquipmentSlot, List<String>> = mapOf(
        EquipmentSlot.HEAD to listOf("Helmet"),
        EquipmentSlot.CHEST to listOf("leftPartHand", "chestplateLeftPart", "rightPartHand", "chestplateRightPart", "ChestplateUp", "Chestplate"),
        EquipmentSlot.LEGS to listOf("Belt", "LeggingLeftStep", "leggingLeft", "leggingRightStep", "leggingRight"),
        EquipmentSlot.FEET to listOf("leftBoot", "rightBoot"),
    )

    private val ARMOR_NODES: Set<String> = NODES.values.flatten().toSet()

    private val locations = HashMap<String, ResourceLocation>()
    private val nonArmorHidden = WeakHashMap<ModelDefinition, Map<String, NodeOverride>>()

    class Result(val overrides: Map<String, NodeOverride>, val any: Boolean)

    fun overrides(entity: LivingEntity): Result {
        val out = HashMap<String, NodeOverride>()
        var any = false
        for ((slot, nodes) in NODES) {
            val stack = entity.getItemBySlot(slot)
            val item = stack.item as? ArmorItem
            val override = if (item != null && item.equipmentSlot == slot) {
                any = true
                val tint = if (item is DyeableLeatherItem) item.getColor(stack) and 0xFFFFFF else 0xFFFFFF
                NodeOverride.textured(texture(entity, stack, item, slot), tint)
            } else {
                NodeOverride.HIDDEN
            }
            for (node in nodes) out[node] = override
        }
        return Result(out, any)
    }

    fun armorOnly(definition: ModelDefinition): Map<String, NodeOverride> = nonArmorHidden.getOrPut(definition) {
        val hidden = HashMap<String, NodeOverride>()
        for (node in definition.allNodes()) {
            val name = node.name() ?: continue
            if (node.mesh() != null && name !in ARMOR_NODES) hidden[name] = NodeOverride.HIDDEN
        }
        hidden
    }

    private fun texture(entity: LivingEntity, stack: ItemStack, item: ArmorItem, slot: EquipmentSlot): ResourceLocation {
        var name = item.material.name
        var domain = "minecraft"
        val colon = name.indexOf(':')
        if (colon != -1) {
            domain = name.substring(0, colon)
            name = name.substring(colon + 1)
        }
        val layer = if (slot == EquipmentSlot.LEGS) 2 else 1
        val path = ForgeHooksClient.getArmorTexture(
            entity, stack,
            String.format(Locale.ROOT, "%s:textures/models/armor/%s_layer_%d.png", domain, name, layer), slot, null,
        )
        return locations.getOrPut(path) { ResourceLocation(path) }
    }
}

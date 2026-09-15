package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Entity
import com.dimalab.storymodengine.client.ui.Grid
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rotate
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.width
import net.minecraft.client.Minecraft
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraftforge.registries.ForgeRegistries

/**
 * Example/reference content, not part of the framework — items, entities and scrolling together, the way a shop or
 * inventory screen would use them.
 *
 * Left: a scrolling `Grid` of slots (wheel, or drag / click the bar) with vanilla tooltips and click-to-select, and below
 * it the same kind of list scrolling sideways inside a box that is scaled and slightly rotated — the case where a clipped
 * layer used to be transformed twice. Right: the selected item large and at half opacity, and the local player in each of
 * the three rotation modes.
 */
@UiScreen("item_test")
fun defineItemTest(): UiScreenDefinition = UiScreenDefinition(
    id = "item_test",
    closeOnEscape = true,
    content = {
        val stacks = remember { sampleStacks() }
        var selectedIndex by remember { mutableStateOf(0) }
        val selected = stacks[selectedIndex]
        val player = Minecraft.getInstance().player

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Row(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .background(0xE01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(14f),
            ) {
                Column(modifier = Modifier.gap(5f)) {
                    caption("Grid(9): wheel, or drag / click the bar")
                    Box(
                        modifier = Modifier
                            .size(UiLength.Px(182f), UiLength.Px(128f))
                            .scrollable()
                            .background(0xFF151A21.toInt())
                            .borderRadius(4f)
                            .padding(4f, 4f, 8f, 4f),
                    ) {
                        Grid(columns = 9, modifier = Modifier.gap(1f)) {
                            stacks.forEachIndexed { index, stack ->
                                slot(stack, selected = index == selectedIndex) { selectedIndex = index }
                            }
                        }
                    }

                    caption("scaled 1.2, rotated 4: sideways list, Shift+wheel")
                    Box(modifier = Modifier.padding(14f, 8f)) {
                        Box(
                            modifier = Modifier
                                .size(UiLength.Px(150f), UiLength.Px(26f))
                                .scale(1.2f)
                                .rotate(4f)
                                .scrollable(vertical = false, horizontal = true)
                                .background(0xFF151A21.toInt())
                                .borderRadius(4f)
                                .padding(2f, 2f, 2f, 6f),
                        ) {
                            Row(modifier = Modifier.gap(1f)) {
                                stacks.take(40).forEachIndexed { index, stack ->
                                    slot(stack, selected = index == selectedIndex) { selectedIndex = index }
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.gap(5f).width(UiLength.Px(160f))) {
                    caption("selected: 48 px, and at 50% opacity")
                    Row(modifier = Modifier.gap(10f)) {
                        Item(selected, modifier = Modifier.size(UiLength.Px(48f), UiLength.Px(48f)))
                        Item(selected, tooltip = false, modifier = Modifier.size(UiLength.Px(48f), UiLength.Px(48f)).opacity(0.5f))
                    }
                    Text(selected.hoverName.string)
                    caption("player: follows mouse  |  fixed 30  |  drag")
                    if (player != null) {
                        Row(modifier = Modifier.gap(6f)) {
                            Entity(player, modifier = portrait())
                            Entity(player, rotation = UiEntityRotation.Fixed(yaw = 30f, pitch = 10f), modifier = portrait())
                            Entity(player, rotation = UiEntityRotation.Drag(), modifier = portrait())
                        }
                    }
                }
            }
        }
    },
)

/** Every seventh registered item, so the list mixes blocks, flat items and tools; some stacked, damageable ones worn. */
private fun sampleStacks(): List<ItemStack> =
    ForgeRegistries.ITEMS.values
        .filter { it != Items.AIR }
        .filterIndexed { index, _ -> index % 7 == 0 }
        .take(160)
        .mapIndexed { index, item ->
            ItemStack(item).also { stack ->
                if (stack.isStackable && index % 3 == 1) {
                    stack.count = minOf(stack.maxStackSize, 2 + index % 40)
                }
                if (stack.isDamageableItem) {
                    stack.damageValue = stack.maxDamage * (1 + index % 3) / 4
                }
            }
        }

@Composable
private fun caption(text: String) {
    Text(text, modifier = Modifier.fontSize(8f).foreground(0xFF9AA4B2.toInt()))
}

@Composable
private fun slot(stack: ItemStack, selected: Boolean, action: () -> Unit) {
    Box(
        modifier = Modifier
            .size(UiLength.Px(18f), UiLength.Px(18f))
            .padding(1f)
            .background(if (selected) 0xFF3E63DD.toInt() else 0xFF2E3440.toInt())
            .borderRadius(2f)
            .hovered { background(0xFF4C566A.toInt()) }
            .onClick { action() },
    ) {
        Item(stack)
    }
}

private fun portrait(): Modifier = Modifier
    .size(UiLength.Px(48f), UiLength.Px(76f))
    .background(0xFF151A21.toInt())
    .borderRadius(4f)

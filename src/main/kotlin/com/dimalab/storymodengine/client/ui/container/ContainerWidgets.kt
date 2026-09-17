package com.dimalab.storymodengine.client.ui.container

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Grid
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Image
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Popup
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiRect
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.containerPanel
import com.dimalab.storymodengine.client.ui.containerSlot
import com.dimalab.storymodengine.client.ui.elevation
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.inputTransparent
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.container.EquipmentContainer
import net.minecraft.world.entity.EquipmentSlot

private const val SLOT_SIZE = 18f
private const val ITEM_SIZE = 16f

@Composable
fun ContainerSlot(index: Int, modifier: Modifier = Modifier, emptyIcon: String? = null) {
    val controller = LocalUiMenu.current ?: return
    val theme = LocalUiTheme.current
    @Suppress("UNUSED_VARIABLE")
    val revision = controller.revision
    val slot = controller.slot(index) ?: return
    val spread = controller.spreadPreview(slot)
    val stack = spread ?: slot.item
    val carrying = !controller.carried.isEmpty

    Box(
        modifier = Modifier
            .size(UiLength.Px(SLOT_SIZE), UiLength.Px(SLOT_SIZE))
            .padding(1f)
            .background(if (spread != null) withAlpha(theme.colors.accent, 0x60) else SLOT_COLOR)
            .borderRadius(2f)
            .hovered { background(if (carrying) withAlpha(theme.colors.accent, 0x50) else SLOT_HOVER) }
            .containerSlot(index)
            .then(modifier),
    ) {
        if (!stack.isEmpty) {
            Item(stack, tooltip = !carrying, modifier = Modifier.size(UiLength.Px(ITEM_SIZE), UiLength.Px(ITEM_SIZE)))
        } else if (emptyIcon != null) {
            Image(emptyIcon, modifier = Modifier.size(UiLength.Px(ITEM_SIZE), UiLength.Px(ITEM_SIZE)).opacity(0.45f))
        }
    }
}

@Composable
fun SlotGrid(start: Int, count: Int, columns: Int = 9, modifier: Modifier = Modifier) {
    Grid(columns = columns, modifier = Modifier.gap(0f).then(modifier)) {
        for (index in start until start + count) {
            ContainerSlot(index)
        }
    }
}

@Composable
fun PlayerInventory(start: Int, modifier: Modifier = Modifier) {
    Column(modifier = Modifier.gap(4f).then(modifier)) {
        SlotGrid(start, 27)
        SlotGrid(start + 27, 9)
    }
}

@Composable
fun EquipmentColumn(start: Int, modifier: Modifier = Modifier) {
    Column(modifier = Modifier.gap(0f).then(modifier)) {
        for (i in EquipmentContainer.ORDER.indices) {
            ContainerSlot(start + i, emptyIcon = emptyIconFor(EquipmentContainer.ORDER[i]))
        }
    }
}

fun emptyIconFor(slot: EquipmentSlot): String = when (slot) {
    EquipmentSlot.HEAD -> "minecraft:textures/item/empty_armor_slot_helmet.png"
    EquipmentSlot.CHEST -> "minecraft:textures/item/empty_armor_slot_chestplate.png"
    EquipmentSlot.LEGS -> "minecraft:textures/item/empty_armor_slot_leggings.png"
    EquipmentSlot.FEET -> "minecraft:textures/item/empty_armor_slot_boots.png"
    EquipmentSlot.MAINHAND -> "minecraft:textures/item/empty_slot_sword.png"
    EquipmentSlot.OFFHAND -> "minecraft:textures/item/empty_armor_slot_shield.png"
}

@Composable
fun ContainerPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val theme = LocalUiTheme.current
    Column(
        modifier = Modifier
            .containerPanel()
            .padding(8f)
            .gap(5f)
            .background(withAlpha(theme.colors.surface, 0xF2))
            .border(1f, theme.colors.border, theme.radius * 2f)
            .then(theme.elevation(3))
            .then(modifier),
    ) {
        content()
    }
}

@Composable
internal fun CarriedStackLayer() {
    val controller = LocalUiMenu.current ?: return
    @Suppress("UNUSED_VARIABLE")
    val revision = controller.revision
    val shown = controller.carriedPreview()
    if (controller.carried.isEmpty) {
        return
    }
    Popup(
        anchorBounds = UiRect(controller.pointerX - ITEM_SIZE / 2f, controller.pointerY - ITEM_SIZE / 2f, 0f, 0f),
        dismissOnOutside = false,
        modifier = Modifier.inputTransparent(),
    ) {
        Box(modifier = Modifier.size(UiLength.Px(ITEM_SIZE), UiLength.Px(ITEM_SIZE))) {
            if (!shown.isEmpty) {
                Item(shown, tooltip = false, modifier = Modifier.size(UiLength.Px(ITEM_SIZE), UiLength.Px(ITEM_SIZE)))
            }
        }
    }
}

private const val SLOT_COLOR = 0xFF2B303A.toInt()
private const val SLOT_HOVER = 0xFF3A414E.toInt()

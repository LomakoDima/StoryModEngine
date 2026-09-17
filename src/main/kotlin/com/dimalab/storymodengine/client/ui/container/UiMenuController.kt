package com.dimalab.storymodengine.client.ui.container

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import kotlin.math.min

class UiMenuController(val menu: AbstractContainerMenu) {

    var revision by mutableStateOf(0)
        private set

    var pointerX by mutableStateOf(0f)
        private set
    var pointerY by mutableStateOf(0f)
        private set

    var watch: (() -> Any?)? = null

    private var snapshot: MutableList<ItemStack> = ArrayList()
    private var carriedSnapshot: ItemStack = ItemStack.EMPTY
    private var watchSnapshot: Any? = null

    private var quickCrafting = false
    private var quickCraftButton = 0
    private var quickCraftType = 0
    private val quickCraftSlots = LinkedHashSet<Slot>()

    private var skipNextRelease = false
    private var doubleClick = false
    private var lastClickSlot: Slot? = null
    private var lastClickTime = 0L
    private var lastClickButton = -1
    private var lastQuickMoved: ItemStack = ItemStack.EMPTY

    private var pickedFrom: Slot? = null

    private val minecraft: Minecraft get() = Minecraft.getInstance()

    val carried: ItemStack get() = menu.carried

    fun slot(index: Int): Slot? = menu.slots.getOrNull(index)

    fun beforeFrame(x: Float, y: Float) {
        if (x != pointerX) pointerX = x
        if (y != pointerY) pointerY = y
        poll()
    }

    private fun poll() {
        var changed = false
        val slots = menu.slots
        if (snapshot.size != slots.size) {
            snapshot = slots.mapTo(ArrayList()) { it.item.copy() }
            changed = true
        } else {
            for (i in slots.indices) {
                val current = slots[i].item
                if (!ItemStack.matches(current, snapshot[i])) {
                    snapshot[i] = current.copy()
                    changed = true
                }
            }
        }
        if (!ItemStack.matches(menu.carried, carriedSnapshot)) {
            carriedSnapshot = menu.carried.copy()
            changed = true
        }
        watch?.let {
            val value = it()
            if (value != watchSnapshot) {
                watchSnapshot = value
                changed = true
            }
        }
        if (changed) {
            revision++
        }
    }

    private fun changed() {
        revision++
    }

    fun press(slot: Slot?, outside: Boolean, button: Int) {
        val mouseKey = InputConstants.Type.MOUSE.getOrCreate(button)
        val pick = minecraft.options.keyPickItem.isActiveAndMatches(mouseKey)
        val now = Util.getMillis()
        doubleClick = lastClickSlot === slot && now - lastClickTime < DOUBLE_CLICK_MILLIS && lastClickButton == button
        skipNextRelease = false
        pickedFrom = null
        if (button != 0 && button != 1 && !pick) {
            hotbarMouse(button, slot)
        } else {
            val id = slotId(slot, outside)
            if (id != -1 && !quickCrafting) {
                if (menu.carried.isEmpty) {
                    if (pick) {
                        click(slot, id, button, ClickType.CLONE)
                    } else {
                        val quickMove = id != OUTSIDE && Screen.hasShiftDown()
                        val type = when {
                            quickMove -> ClickType.QUICK_MOVE
                            id == OUTSIDE -> ClickType.THROW
                            else -> ClickType.PICKUP
                        }
                        if (quickMove) {
                            lastQuickMoved = if (slot != null && slot.hasItem()) slot.item.copy() else ItemStack.EMPTY
                        }
                        click(slot, id, button, type)
                        if (type == ClickType.PICKUP && slot != null && !menu.carried.isEmpty) {
                            pickedFrom = slot
                        }
                    }
                    skipNextRelease = true
                } else {
                    quickCrafting = true
                    quickCraftButton = button
                    quickCraftSlots.clear()
                    quickCraftType = when {
                        button == 0 -> 0
                        button == 1 -> 1
                        else -> 2
                    }
                    changed()
                }
            }
        }
        lastClickSlot = slot
        lastClickTime = now
        lastClickButton = button
    }

    fun drag(slot: Slot?) {
        val carried = menu.carried
        if (quickCrafting && slot != null && !carried.isEmpty &&
            (carried.count > quickCraftSlots.size || quickCraftType == 2) &&
            AbstractContainerMenu.canItemQuickReplace(slot, carried, true) && slot.mayPlace(carried) && menu.canDragTo(slot)
        ) {
            if (quickCraftSlots.add(slot)) {
                changed()
            }
        }
    }

    fun release(slot: Slot?, outside: Boolean, button: Int) {
        val mouseKey = InputConstants.Type.MOUSE.getOrCreate(button)
        val id = slotId(slot, outside)
        if (doubleClick && slot != null && button == 0 && menu.canTakeItemForPickAll(ItemStack.EMPTY, slot)) {
            if (Screen.hasShiftDown()) {
                if (!lastQuickMoved.isEmpty) {
                    val player = minecraft.player
                    for (other in menu.slots) {
                        if (player != null && other.mayPickup(player) && other.hasItem() && other.isSameInventory(slot) &&
                            AbstractContainerMenu.canItemQuickReplace(other, lastQuickMoved, true)
                        ) {
                            click(other, other.index, button, ClickType.QUICK_MOVE)
                        }
                    }
                }
            } else {
                click(slot, id, button, ClickType.PICKUP_ALL)
            }
            doubleClick = false
            lastClickTime = 0L
        } else {
            if (quickCrafting && quickCraftButton != button) {
                endQuickCraft()
                skipNextRelease = true
                return
            }
            if (skipNextRelease) {
                skipNextRelease = false
                val from = pickedFrom
                pickedFrom = null
                if (from != null && slot != null && slot !== from && !menu.carried.isEmpty) {
                    click(slot, slot.index, 0, ClickType.PICKUP)
                }
                endQuickCraft()
                return
            }
            if (quickCrafting && quickCraftSlots.isNotEmpty()) {
                click(null, OUTSIDE, AbstractContainerMenu.getQuickcraftMask(0, quickCraftType), ClickType.QUICK_CRAFT)
                for (target in quickCraftSlots) {
                    click(target, target.index, AbstractContainerMenu.getQuickcraftMask(1, quickCraftType), ClickType.QUICK_CRAFT)
                }
                click(null, OUTSIDE, AbstractContainerMenu.getQuickcraftMask(2, quickCraftType), ClickType.QUICK_CRAFT)
            } else if (!menu.carried.isEmpty) {
                if (minecraft.options.keyPickItem.isActiveAndMatches(mouseKey)) {
                    click(slot, id, button, ClickType.CLONE)
                } else {
                    val quickMove = id != OUTSIDE && Screen.hasShiftDown()
                    if (quickMove) {
                        lastQuickMoved = if (slot != null && slot.hasItem()) slot.item.copy() else ItemStack.EMPTY
                    }
                    click(slot, id, button, if (quickMove) ClickType.QUICK_MOVE else ClickType.PICKUP)
                }
            }
        }
        if (menu.carried.isEmpty) {
            lastClickTime = 0L
        }
        endQuickCraft()
    }

    private fun endQuickCraft() {
        if (quickCrafting || quickCraftSlots.isNotEmpty()) {
            quickCrafting = false
            quickCraftSlots.clear()
            changed()
        }
    }

    private fun hotbarMouse(button: Int, hovered: Slot?) {
        if (hovered == null || !menu.carried.isEmpty) {
            return
        }
        val options = minecraft.options
        if (options.keySwapOffhand.matchesMouse(button)) {
            click(hovered, hovered.index, OFFHAND_BUTTON, ClickType.SWAP)
            return
        }
        for (i in 0 until 9) {
            if (options.keyHotbarSlots[i].matchesMouse(button)) {
                click(hovered, hovered.index, i, ClickType.SWAP)
            }
        }
    }

    fun isInventoryKey(keyCode: Int, scanCode: Int): Boolean =
        minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))

    fun keyPressed(keyCode: Int, scanCode: Int, hovered: Slot?): Boolean {
        val key = InputConstants.getKey(keyCode, scanCode)
        val options = minecraft.options
        var handled = false
        if (menu.carried.isEmpty && hovered != null) {
            if (options.keySwapOffhand.isActiveAndMatches(key)) {
                click(hovered, hovered.index, OFFHAND_BUTTON, ClickType.SWAP)
                handled = true
            } else {
                for (i in 0 until 9) {
                    if (options.keyHotbarSlots[i].isActiveAndMatches(key)) {
                        click(hovered, hovered.index, i, ClickType.SWAP)
                        handled = true
                        break
                    }
                }
            }
        }
        if (hovered != null && hovered.hasItem()) {
            if (options.keyPickItem.isActiveAndMatches(key)) {
                click(hovered, hovered.index, 0, ClickType.CLONE)
                handled = true
            } else if (options.keyDrop.isActiveAndMatches(key)) {
                click(hovered, hovered.index, if (Screen.hasControlDown()) 1 else 0, ClickType.THROW)
                handled = true
            }
        } else if (options.keyDrop.isActiveAndMatches(key)) {
            handled = true
        }
        return handled
    }

    fun spreadPreview(slot: Slot): ItemStack? {
        val carried = menu.carried
        if (!quickCrafting || carried.isEmpty || quickCraftSlots.size <= 1 || slot !in quickCraftSlots) {
            return null
        }
        if (!AbstractContainerMenu.canItemQuickReplace(slot, carried, true) || !menu.canDragTo(slot)) {
            return null
        }
        return carried.copyWithCount(placedIn(slot, carried))
    }

    fun carriedPreview(): ItemStack {
        val carried = menu.carried
        if (!quickCrafting || carried.isEmpty || quickCraftSlots.size <= 1) {
            return carried
        }
        if (quickCraftType == 2) {
            return carried.copyWithCount(carried.maxStackSize)
        }
        var remainder = carried.count
        for (slot in quickCraftSlots) {
            val existing = if (slot.hasItem()) slot.item.count else 0
            remainder -= placedIn(slot, carried) - existing
        }
        return if (remainder <= 0) ItemStack.EMPTY else carried.copyWithCount(remainder)
    }

    private fun placedIn(slot: Slot, carried: ItemStack): Int {
        val existing = if (slot.hasItem()) slot.item.count else 0
        val max = min(carried.maxStackSize, slot.getMaxStackSize(carried))
        return min(AbstractContainerMenu.getQuickCraftPlaceCount(quickCraftSlots, quickCraftType, carried) + existing, max)
    }

    private fun slotId(slot: Slot?, outside: Boolean): Int = when {
        slot != null -> slot.index
        outside -> OUTSIDE
        else -> -1
    }

    fun click(slot: Slot?, slotId: Int, button: Int, type: ClickType) {
        val player = minecraft.player ?: return
        val gameMode = minecraft.gameMode ?: return
        gameMode.handleInventoryMouseClick(menu.containerId, slot?.index ?: slotId, button, type, player)
        poll()
    }

    private companion object {
        const val OUTSIDE = -999
        const val OFFHAND_BUTTON = 40
        const val DOUBLE_CLICK_MILLIS = 250L
    }
}

val LocalUiMenu = staticCompositionLocalOf<UiMenuController?> { null }

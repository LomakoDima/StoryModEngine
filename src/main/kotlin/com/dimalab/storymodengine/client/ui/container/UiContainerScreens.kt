package com.dimalab.storymodengine.client.ui.container

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.common.container.SmeMenus
import net.minecraft.client.gui.screens.MenuScreens
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.MenuType

object UiContainerScreens {

    @JvmStatic
    fun <M : AbstractContainerMenu> register(type: MenuType<M>, content: @Composable (M) -> Unit) {
        MenuScreens.register(type, MenuScreens.ScreenConstructor<M, SmeUiContainerScreen<M>> { menu, inventory, title ->
            SmeUiContainerScreen(menu, inventory, title, content)
        })
    }

    @JvmStatic
    fun registerBuiltins() {
        register(SmeMenus.CONTAINER.get()) { ContainerMenuScreen(it) }
        register(SmeMenus.TRADE.get()) { TradeMenuScreen(it) }
    }
}

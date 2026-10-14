package com.dimalab.storymodengine.mixin.client.creative;

import com.dimalab.storymodengine.client.creative.CreativeTabs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {

    @Unique
    private CreativeModeTab storymodengine$renderingTab;

    @Inject(method = "renderTabButton", at = @At("HEAD"))
    private void storymodengine$rememberTab(GuiGraphics graphics, CreativeModeTab tab, CallbackInfo ci) {
        storymodengine$renderingTab = tab;
    }

    @Redirect(method = "renderTabButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem(Lnet/minecraft/world/item/ItemStack;II)V"))
    private void storymodengine$renderIcon(GuiGraphics graphics, ItemStack stack, int x, int y) {
        if (!CreativeTabs.renderTabIcon(graphics, storymodengine$renderingTab, x, y)) graphics.renderItem(stack, x, y);
    }
}

package com.dimalab.storymodengine.mixin.client.playermodel;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemInHandRenderer.class)
public interface ItemInHandRendererAccessor {

    @Accessor("mainHandHeight")
    float storymodengine$mainHandHeight();

    @Accessor("oMainHandHeight")
    float storymodengine$oMainHandHeight();

    @Accessor("offHandHeight")
    float storymodengine$offHandHeight();

    @Accessor("oOffHandHeight")
    float storymodengine$oOffHandHeight();

    @Accessor("mainHandItem")
    ItemStack storymodengine$mainHandItem();

    @Accessor("offHandItem")
    ItemStack storymodengine$offHandItem();
}

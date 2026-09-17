package com.dimalab.storymodengine.client.container;

import com.dimalab.storymodengine.common.container.SmeTradeMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffers;

public final class ClientTradeOffers {

    private ClientTradeOffers() {
    }

    public static void apply(int containerId, CompoundTag offers) {
        Player player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu.containerId == containerId && player.containerMenu instanceof SmeTradeMenu menu) {
            menu.overrideOffers(new MerchantOffers(offers));
        }
    }
}

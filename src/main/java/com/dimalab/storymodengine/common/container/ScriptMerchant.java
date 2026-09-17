package com.dimalab.storymodengine.common.container;

import com.dimalab.storymodengine.common.container.network.TradeOffersPacket;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

public final class ScriptMerchant implements Merchant {

    private final NpcEntity npc;
    private final String tradeName;
    private MerchantOffers offers;
    @Nullable
    private Player tradingPlayer;
    private int containerId = -1;

    private ScriptMerchant(NpcEntity npc, String tradeName, MerchantOffers offers) {
        this.npc = npc;
        this.tradeName = tradeName;
        this.offers = offers;
    }

    public static ScriptMerchant of(NpcEntity npc, TradeDefinition definition) {
        int[] uses = npc.tradeUses(definition.name());
        MerchantOffers offers = new MerchantOffers();
        for (int i = 0; i < definition.offers().size(); i++) {
            TradeDefinition.Offer offer = definition.offers().get(i);
            ItemStack cost = stack(offer.costItemId(), offer.costCount(), definition.name());
            ItemStack result = stack(offer.resultItemId(), offer.resultCount(), definition.name());
            ItemStack secondCost = offer.secondCostItemId() == null ? ItemStack.EMPTY
                    : stack(offer.secondCostItemId(), offer.secondCostCount(), definition.name());
            if (cost.isEmpty() || result.isEmpty() || (offer.secondCostItemId() != null && secondCost.isEmpty())) {
                continue;
            }
            int used = i < uses.length ? uses[i] : 0;
            offers.add(new MerchantOffer(cost, secondCost, result, used, offer.maxUses(), 0, 0f));
        }
        return new ScriptMerchant(npc, definition.name(), offers);
    }

    private static ItemStack stack(String itemId, int count, String trade) {
        ResourceLocation id = ResourceLocation.tryParse(itemId.contains(":") ? itemId : "minecraft:" + itemId);
        Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
        if (item == null || id == null || !ForgeRegistries.ITEMS.containsKey(id)) {
            EngineLog.channel("Container").warn("trade '{}': unknown item '{}' — offer skipped", trade, itemId);
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, Math.max(1, count));
    }

    public NpcEntity npc() {
        return npc;
    }

    void attach(int containerId) {
        this.containerId = containerId;
    }

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        this.tradingPlayer = player;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        this.offers = offers;
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        int[] uses = new int[offers.size()];
        for (int i = 0; i < uses.length; i++) {
            uses[i] = offers.get(i).getUses();
        }
        npc.setTradeUses(tradeName, uses);
        npc.level().playSound(null, npc.getX(), npc.getY(), npc.getZ(), getNotifyTradeSound(), SoundSource.NEUTRAL, 0.6F, 1.0F);
        if (tradingPlayer instanceof ServerPlayer player && containerId >= 0) {
            Network.sendToPlayer(player, new TradeOffersPacket(containerId, offers.createTag()));
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
    }

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {
    }

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.ITEM_PICKUP;
    }

    @Override
    public boolean isClientSide() {
        return false;
    }
}

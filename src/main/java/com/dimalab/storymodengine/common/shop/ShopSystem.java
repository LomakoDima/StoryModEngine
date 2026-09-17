package com.dimalab.storymodengine.common.shop;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.ui.UiSession;
import com.dimalab.storymodengine.common.ui.UiSessionManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class ShopSystem {

    public static final String SCREEN_ID = "storymodengine:shop";

    private static final int BALANCE_REFRESH_TICKS = 10;
    private static final int MAX_QUANTITY = 640;

    private static final class OpenShop {
        final String shopId;
        int balance;
        int serial;

        OpenShop(String shopId, int balance) {
            this.shopId = shopId;
            this.balance = balance;
        }
    }

    private static final Map<UiSession, OpenShop> OPEN = new ConcurrentHashMap<>();

    private static int ticks;

    private ShopSystem() {
    }

    public static void open(ServerPlayer player, String shopId) {
        ShopDefinition shop = ShopDefinitionRegistry.get(shopId);
        if (shop == null) {
            EngineLog.channel("Shop").warn("open_shop: no shop declared under the name '{}'", shopId);
            return;
        }
        if (resolveItem(shop.currencyItemId()) == null) {
            EngineLog.channel("Shop").warn("open_shop: shop '{}' uses unknown currency item '{}'", shopId, shop.currencyItemId());
            return;
        }
        UiSessionManager.open(player, SCREEN_ID, session -> {
            session.putString("title", shop.name());
            session.putString("currency", shop.currencyItemId());
            session.put("entries", catalog(shop));
            int balance = balanceOf(player, shop);
            session.putInt("balance", balance);
            session.onEvent(payload -> {
                if ("buy".equals(payload.getString("action"))) {
                    buy(session, shopId, payload.getInt("entry"), payload.getInt("quantity"));
                }
            });
            session.onClose(() -> OPEN.remove(session));
            OPEN.put(session, new OpenShop(shopId, balance));
        });
    }

    private static void buy(UiSession session, String shopId, int entryIndex, int quantity) {
        ServerPlayer player = session.player();
        ShopDefinition shop = ShopDefinitionRegistry.get(shopId);
        if (shop == null || entryIndex < 0 || entryIndex >= shop.entries().size() || quantity < 1) {
            EngineLog.channel("Shop").warn("buy: entry {} / quantity {} not available in shop '{}'", entryIndex, quantity, shopId);
            sendResult(session, shop, "unavailable", "", 0, 0);
            return;
        }
        quantity = Math.min(quantity, MAX_QUANTITY);
        ShopEntry entry = shop.entries().get(entryIndex);
        Item currency = resolveItem(shop.currencyItemId());
        Item reward = resolveItem(entry.itemId());
        if (currency == null || reward == null) {
            EngineLog.channel("Shop").warn("buy: shop '{}' references an unknown item id", shopId);
            sendResult(session, shop, "unavailable", entry.itemId(), 0, 0);
            return;
        }

        int totalCost = entry.price() * quantity;
        int count = entry.count() * quantity;
        if (player.getInventory().countItem(currency) < totalCost) {
            sendResult(session, shop, "insufficient", entry.itemId(), count, totalCost);
            return;
        }

        ContainerHelper.clearOrCountMatchingItems(player.getInventory(), stack -> stack.getItem() == currency, totalCost, false);
        ItemStack rewardStack = new ItemStack(reward, count);
        boolean dropped = false;
        if (!player.getInventory().add(rewardStack)) {
            player.drop(rewardStack, false);
            dropped = true;
        }
        sendResult(session, shop, dropped ? "dropped" : "bought", entry.itemId(), count, totalCost);
    }

    private static void sendResult(UiSession session, ShopDefinition shop, String kind, String itemId, int count, int cost) {
        OpenShop open = OPEN.get(session);
        if (open == null) {
            return;
        }
        CompoundTag result = new CompoundTag();
        result.putInt("serial", ++open.serial);
        result.putString("kind", kind);
        result.putString("item", itemId);
        result.putInt("count", count);
        result.putInt("cost", cost);
        int balance = shop == null ? open.balance : balanceOf(session.player(), shop);
        open.balance = balance;
        session.edit(batch -> {
            batch.put("result", result);
            batch.putInt("balance", balance);
        });
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || OPEN.isEmpty() || ++ticks % BALANCE_REFRESH_TICKS != 0) {
            return;
        }
        for (Map.Entry<UiSession, OpenShop> entry : OPEN.entrySet()) {
            UiSession session = entry.getKey();
            OpenShop open = entry.getValue();
            ServerPlayer player = session.player();
            if (!session.isOpen() || player.hasDisconnected()) {
                OPEN.remove(session);
                continue;
            }
            ShopDefinition shop = ShopDefinitionRegistry.get(open.shopId);
            if (shop == null) {
                continue;
            }
            int balance = balanceOf(player, shop);
            if (open.balance != balance) {
                open.balance = balance;
                session.putInt("balance", balance);
            }
        }
    }

    private static ListTag catalog(ShopDefinition shop) {
        ListTag entries = new ListTag();
        for (ShopEntry entry : shop.entries()) {
            CompoundTag tag = new CompoundTag();
            tag.putString("item", entry.itemId());
            tag.putInt("price", entry.price());
            tag.putInt("count", entry.count());
            if (entry.category() != null) {
                tag.putString("category", entry.category());
            }
            entries.add(tag);
        }
        return entries;
    }

    private static int balanceOf(ServerPlayer player, ShopDefinition shop) {
        Item currency = resolveItem(shop.currencyItemId());
        return currency == null ? 0 : player.getInventory().countItem(currency);
    }

    private static Item resolveItem(String rawId) {
        ResourceLocation id = ResourceLocation.tryParse(rawId.contains(":") ? rawId : "minecraft:" + rawId);
        return id == null || !ForgeRegistries.ITEMS.containsKey(id) ? null : ForgeRegistries.ITEMS.getValue(id);
    }
}

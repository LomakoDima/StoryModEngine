package com.dimalab.storymodengine.common.event.bridge;

import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.bridgeevent.BlockInteractionEvent;
import com.dimalab.storymodengine.common.quest.bridgeevent.EntityInteractionEvent;
import com.dimalab.storymodengine.common.quest.bridgeevent.EntityKilledEvent;
import com.dimalab.storymodengine.common.quest.bridgeevent.ItemCollectedEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.concurrent.atomic.AtomicBoolean;

public final class MinecraftEventBridge {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private MinecraftEventBridge() {
    }

    public static void registerOnce() {
        if (REGISTERED.compareAndSet(false, true)) {
            MinecraftForge.EVENT_BUS.register(MinecraftEventBridge.class);
        }
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EngineLog.channel("Events").trace("Bridging PlayerLoggedInEvent → PlayerConnectedEvent for {}", player.getGameProfile().getName());
            Events.post(new PlayerConnectedEvent(player));
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            EngineLog.channel("Events").trace("Bridging PlayerLoggedOutEvent → PlayerDisconnectedEvent for {}", player.getGameProfile().getName());
            Events.post(new PlayerDisconnectedEvent(player));
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer killer) {
            ResourceLocation entityTypeId = ForgeRegistries.ENTITY_TYPES.getKey(event.getEntity().getType());
            if (entityTypeId != null) {
                Events.post(new EntityKilledEvent(killer, entityTypeId));
            }
        }
    }

    @SubscribeEvent
    public static void onItemPickup(EntityItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ItemStack stack = event.getItem().getItem();
            ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (itemId != null) {
                Events.post(new ItemCollectedEvent(player, itemId, stack.getCount()));
            }
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Entity target = event.getTarget();
            ResourceLocation entityTypeId = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
            if (entityTypeId != null) {
                Events.post(new EntityInteractionEvent(player, entityTypeId));
            }
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(event.getLevel().getBlockState(event.getPos()).getBlock());
            if (blockId != null) {
                Events.post(new BlockInteractionEvent(player, event.getPos(), blockId));
            }
        }
    }
}

package com.dimalab.storymodengine.common.capabilities;

import com.dimalab.storymodengine.api.capabilities.OwnerKind;
import com.dimalab.storymodengine.common.capabilities.registry.CapabilityRegistry;
import com.dimalab.storymodengine.common.capabilities.storage.CapabilityStorage;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.concurrent.atomic.AtomicBoolean;

public final class CapabilityLifecycle {

    public static final Capability<CapabilityStorage> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {
    });

    private static final ResourceLocation KEY = ResourceLocation.fromNamespaceAndPath("storymodengine", "data");
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private CapabilityLifecycle() {
    }

    public static void registerOnce(IEventBus modEventBus) {
        if (REGISTERED.compareAndSet(false, true)) {
            modEventBus.addListener((RegisterCapabilitiesEvent event) -> event.register(CapabilityStorage.class));
            MinecraftForge.EVENT_BUS.register(CapabilityLifecycle.class);
        }
    }

    @SubscribeEvent
    public static void attachEntity(AttachCapabilitiesEvent<Entity> event) {
        attach(event, OwnerKind.ENTITY);
    }

    @SubscribeEvent
    public static void attachBlockEntity(AttachCapabilitiesEvent<BlockEntity> event) {
        attach(event, OwnerKind.BLOCK_ENTITY);
    }

    @SubscribeEvent
    public static void attachLevel(AttachCapabilitiesEvent<Level> event) {
        attach(event, OwnerKind.LEVEL);
    }

    private static void attach(AttachCapabilitiesEvent<?> event, OwnerKind kind) {
        if (CapabilityRegistry.forOwner(kind).isEmpty()) {
            return;
        }
        CapabilityStorage storage = new CapabilityStorage(kind);
        event.addCapability(KEY, storage);
        event.addListener(storage::invalidate);
        EngineLog.channel("Capabilities").trace(
                "Attached data ({}) → {}", kind, event.getObject().getClass().getSimpleName());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (CapabilityRegistry.forOwner(OwnerKind.ENTITY).isEmpty()) {
            return;
        }
        Player original = event.getOriginal();
        Player fresh = event.getEntity();

        original.reviveCaps();
        try {
            original.getCapability(CAPABILITY).ifPresent(oldStorage ->
                    fresh.getCapability(CAPABILITY).ifPresent(newStorage -> {
                        newStorage.copyFrom(oldStorage);
                        EngineLog.channel("Capabilities").debug(
                                "Carried player data across {} for {}",
                                event.isWasDeath() ? "death/respawn" : "dimension change",
                                fresh.getGameProfile().getName());
                    }));
        } finally {
            original.invalidateCaps();
        }
    }
}

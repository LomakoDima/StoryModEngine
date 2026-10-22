package com.dimalab.storymodengine.common.movement;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class LocomotionServer {

    public static final int WALK = 0;
    public static final int RUN = 1;
    public static final int MODES = 2;

    private static final UUID WALK_MODIFIER = UUID.fromString("5b0d1c4e-4f0a-4b8e-9a61-3c1f7e2d9a10");
    private static final double WALK_FACTOR = -0.5;

    private record State(int gait, int mode) {
    }

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();

    private LocomotionServer() {
    }

    public static void apply(ServerPlayer player, int gait, int mode) {
        int safeGait = gait == WALK ? WALK : RUN;
        int safeMode = mode >= 0 && mode < MODES ? mode : 0;
        STATES.put(player.getUUID(), new State(safeGait, safeMode));
        applyModifier(player, safeGait);
        Network.sendToTracking(player, new LocomotionStatePacket(player.getId(), safeGait, safeMode));
    }

    private static void applyModifier(ServerPlayer player, int gait) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(WALK_MODIFIER);
        if (gait == WALK) {
            speed.addTransientModifier(new AttributeModifier(WALK_MODIFIER, "storymodengine walk gait", WALK_FACTOR,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LocomotionRules rules = LocomotionRules.server();
            Network.sendToPlayer(player, new LocomotionRulesPacket(rules.mantleEnabled(), rules.vaultEnabled(), rules.maxMantleHeight()));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
        MantleRequestPacket.forget(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            State state = STATES.get(player.getUUID());
            if (state != null) {
                applyModifier(player, state.gait());
            }
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        Entity target = event.getTarget();
        if (!(event.getEntity() instanceof ServerPlayer viewer) || !(target instanceof ServerPlayer)) {
            return;
        }
        State state = STATES.get(target.getUUID());
        if (state != null) {
            Network.sendToPlayer(viewer, new LocomotionStatePacket(target.getId(), state.gait(), state.mode()));
        }
    }
}

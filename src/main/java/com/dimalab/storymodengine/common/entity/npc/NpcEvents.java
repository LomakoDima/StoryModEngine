package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.common.entity.npc.template.NpcLogicRegistry;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.scripting.api.SmeContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class NpcEvents {

    private static final double DEATH_WITNESS_RADIUS = 64.0;
    private static final int NEAR_INTERVAL = 10;

    private NpcEvents() {
    }

    public static boolean fire(NpcEntity npc, String event, ServerPlayer player, Entity attacker) {
        NpcLogicRegistry.Logic logic = NpcLogicRegistry.forNpc(npc);
        ResourceLocation flow = logic == null ? null : logic.event(event);
        if (flow == null || player == null) return false;
        FlowManager.start(flow, player, SmeContext.of(SmeContext.SELF, npc, SmeContext.ATTACKER, attacker, SmeContext.TARGET, attacker));
        return true;
    }

    public static void onHit(NpcEntity npc, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            fire(npc, NpcLogicRegistry.HIT, player, player);
        }
    }

    public static void onDeath(NpcEntity npc, DamageSource source) {
        NpcLogicRegistry.Logic logic = NpcLogicRegistry.forNpc(npc);
        if (logic == null || !logic.has(NpcLogicRegistry.DEATH)) return;
        Entity killer = source.getEntity();
        if (killer instanceof ServerPlayer player) {
            fire(npc, NpcLogicRegistry.DEATH, player, player);
            return;
        }
        if (!(npc.level() instanceof ServerLevel level)) return;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(npc) <= DEATH_WITNESS_RADIUS * DEATH_WITNESS_RADIUS) {
                fire(npc, NpcLogicRegistry.DEATH, player, killer);
            }
        }
    }

    public static void tickNear(NpcEntity npc, Set<UUID> inside) {
        if (npc.tickCount % NEAR_INTERVAL != 0 || !(npc.level() instanceof ServerLevel level)) return;
        NpcLogicRegistry.Logic logic = NpcLogicRegistry.forNpc(npc);
        if (logic == null || !logic.has(NpcLogicRegistry.NEAR)) {
            inside.clear();
            return;
        }
        double radius = logic.nearRadius();
        Set<UUID> now = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.distanceToSqr(npc) > radius * radius) continue;
            now.add(player.getUUID());
            if (!inside.contains(player.getUUID())) {
                fire(npc, NpcLogicRegistry.NEAR, player, null);
            }
        }
        inside.clear();
        inside.addAll(now);
    }
}

package com.dimalab.storymodengine.common.vfx;

import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.vfx.network.VfxPlayPacket;
import com.dimalab.storymodengine.common.vfx.network.VfxStopPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

public final class ServerVfx {

    public static final double DEFAULT_RANGE = 128.0;

    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    private ServerVfx() {
    }

    public static ServerEffectHandle play(ServerLevel level, ResourceLocation effect, Vec3 position) {
        return play(level, effect, position, Map.of());
    }

    public static ServerEffectHandle play(ServerLevel level, ResourceLocation effect, Vec3 position, Map<String, Double> params) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(position) <= DEFAULT_RANGE * DEFAULT_RANGE) {
                players.add(player);
            }
        }
        return send(level, effect, position, -1, Vec3.ZERO, false, params, players, "", null, "", null);
    }

    public static ServerEffectHandle playOn(Entity entity, ResourceLocation effect, Vec3 offset, boolean followYaw, Map<String, Double> params) {
        return playOn(entity, effect, offset, followYaw, params, "");
    }

    public static ServerEffectHandle playOn(Entity entity, ResourceLocation effect, Vec3 offset, boolean followYaw, Map<String, Double> params, String bone) {
        if (!(entity.level() instanceof ServerLevel level)) {
            throw new IllegalArgumentException("playOn needs a server-side entity");
        }
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player == entity || player.distanceToSqr(entity) <= DEFAULT_RANGE * DEFAULT_RANGE) {
                players.add(player);
            }
        }
        return send(level, effect, entity.position().add(offset), entity.getId(), offset, followYaw, params, players,
                bone == null ? "" : bone, null, "", null);
    }

    public static ServerEffectHandle playBeam(Entity from, String fromBone, Entity to, String toBone, ResourceLocation effect, Map<String, Double> params) {
        if (!(from.level() instanceof ServerLevel level)) {
            throw new IllegalArgumentException("playBeam needs a server-side entity");
        }
        Vec3 offset = fromBone == null || fromBone.isEmpty() ? new Vec3(0, from.getBbHeight() * 0.6, 0) : Vec3.ZERO;
        return send(level, effect, from.position().add(offset), from.getId(), offset, false, params, nearby(level, from.position(), from),
                fromBone == null ? "" : fromBone, to, toBone == null ? "" : toBone, null);
    }

    public static ServerEffectHandle playBeam(Entity from, String fromBone, Vec3 to, ResourceLocation effect, Map<String, Double> params) {
        if (!(from.level() instanceof ServerLevel level)) {
            throw new IllegalArgumentException("playBeam needs a server-side entity");
        }
        Vec3 offset = fromBone == null || fromBone.isEmpty() ? new Vec3(0, from.getBbHeight() * 0.6, 0) : Vec3.ZERO;
        return send(level, effect, from.position().add(offset), from.getId(), offset, false, params, nearby(level, from.position(), from),
                fromBone == null ? "" : fromBone, null, "", to);
    }

    public static ServerEffectHandle playBeam(ServerLevel level, Vec3 from, Vec3 to, ResourceLocation effect, Map<String, Double> params) {
        return send(level, effect, from, -1, Vec3.ZERO, false, params, nearby(level, from, null), "", null, "", to);
    }

    private static List<ServerPlayer> nearby(ServerLevel level, Vec3 position, Entity self) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player == self || player.distanceToSqr(position) <= DEFAULT_RANGE * DEFAULT_RANGE) {
                players.add(player);
            }
        }
        return players;
    }

    public static void stopAll(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            Network.sendToPlayer(player, new VfxStopPacket(-1, false));
        }
    }

    private static ServerEffectHandle send(ServerLevel level, ResourceLocation effect, Vec3 position, int entityId, Vec3 offset,
                                           boolean followYaw, Map<String, Double> params, List<ServerPlayer> players,
                                           String bone, Entity target, String targetBone, Vec3 targetPoint) {
        int netId = NEXT_ID.getAndIncrement();
        long seed = ThreadLocalRandom.current().nextLong();
        VfxPlayPacket packet = new VfxPlayPacket(netId, effect.toString(), position.x, position.y, position.z, entityId,
                (float) offset.x, (float) offset.y, (float) offset.z, followYaw, seed, Map.copyOf(params), bone,
                target == null ? -1 : target.getId(), targetBone, targetPoint != null,
                targetPoint == null ? 0 : targetPoint.x, targetPoint == null ? 0 : targetPoint.y, targetPoint == null ? 0 : targetPoint.z);
        List<UUID> recipients = new ArrayList<>(players.size());
        for (ServerPlayer player : players) {
            Network.sendToPlayer(player, packet);
            recipients.add(player.getUUID());
        }
        return new ServerEffectHandle(netId, effect, level, recipients);
    }
}

package com.dimalab.storymodengine.common.movement;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Packet
public record MantleRequestPacket(int type, double startX, double startY, double startZ, double top,
                                  double targetX, double targetY, double targetZ, double edgeX, double edgeZ, float yaw)
        implements ServerboundPacket, PacketHandler {

    private static final int COOLDOWN_TICKS = 4;
    private static final Map<UUID, Long> LAST = new ConcurrentHashMap<>();

    public static MantleRequestPacket of(MantleGeometry.Plan plan) {
        return new MantleRequestPacket(plan.type(), plan.start().x, plan.start().y, plan.start().z, plan.top(),
                plan.target().x, plan.target().y, plan.target().z, plan.edge().x, plan.edge().z, plan.yaw());
    }

    public MantleGeometry.Plan plan() {
        return new MantleGeometry.Plan(type, new Vec3(startX, startY, startZ), top, new Vec3(targetX, targetY, targetZ),
                new Vec3(edgeX, top, edgeZ), yaw);
    }

    static void forget(UUID player) {
        LAST.remove(player);
    }

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        if (sender == null) {
            return;
        }
        MantleGeometry.Plan plan = plan();
        long now = sender.level().getGameTime();
        Long last = LAST.get(sender.getUUID());
        boolean cooling = last != null && now - last < plan.ticks() + COOLDOWN_TICKS - 2;
        if (cooling || !MantleGeometry.validate(sender, plan, LocomotionRules.server())) {
            sender.connection.teleport(sender.getX(), sender.getY(), sender.getZ(), sender.getYRot(), sender.getXRot());
            Network.sendToPlayer(sender, new MantleRejectPacket(sender.getId()));
            return;
        }
        LAST.put(sender.getUUID(), now);
        sender.fallDistance = 0f;
        Network.sendToTracking(sender, new MantlePacket(sender.getId(), type, yaw, plan.ticks(), edgeX, top, edgeZ));
    }
}

package com.dimalab.storymodengine.common.model.gizmo;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@Packet
public record PropTransformPacket(int entityId, double x, double y, double z, Quaternionf rotation, Vector3f scale)
        implements ServerboundPacket, PacketHandler {

    public static final int PERMISSION_LEVEL = 2;
    private static final double MAX_DISTANCE = 64.0;

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (sender == null) {
            return;
        }
        if (!sender.hasPermissions(PERMISSION_LEVEL)) {
            EngineLog.channel("Gizmo").warn("{} tried to move a prop without operator permissions — dropping", sender.getGameProfile().getName());
            return;
        }
        if (!(sender.level().getEntity(entityId) instanceof ModelEntity prop)) {
            return;
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return;
        }
        double maxDistanceSq = MAX_DISTANCE * MAX_DISTANCE;
        if (sender.distanceToSqr(prop) > maxDistanceSq || sender.distanceToSqr(x, y, z) > maxDistanceSq) {
            return;
        }
        prop.moveTo(x, y, z, prop.getYRot(), prop.getXRot());
        prop.setModelRotation(rotation);
        prop.setModelScale(scale);
    }
}

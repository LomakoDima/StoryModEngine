package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@Packet
public record EditorSpawnPropPacket(String model, double x, double y, double z, Quaternionf rotation, Vector3f scale, boolean select)
        implements ServerboundPacket, PacketHandler {

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> spawn(sender));
    }

    private void spawn(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "spawn a prop") || !EditorPermissions.inRange(sender, x, y, z)) {
            return;
        }
        if (ModelPhysics.resolve(model) == null) {
            EngineLog.channel("Editor").warn("No model named '{}' — nothing spawned. Put it in resourcepacks/SME Project/assets/storymodengine/storymodengine/models/", model).toChat(sender);
            return;
        }
        ServerLevel level = sender.serverLevel();
        ModelEntity prop = ModEntities.MODEL.get().create(level);
        if (prop == null) {
            return;
        }
        prop.moveTo(x, y, z, 0f, 0f);
        prop.setModelName(model);
        prop.setModelRotation(rotation);
        prop.setModelScale(scale);
        level.addFreshEntity(prop);
        Network.sendToPlayer(sender, new EditorSpawnedPacket(prop.getId(), prop.getUUID(), model, select));
    }
}

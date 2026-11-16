package com.dimalab.storymodengine.common.editor;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.ActorIndex;
import com.dimalab.storymodengine.common.actor.ActorKind;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.entity.custom.ModelEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcLookup;
import com.dimalab.storymodengine.common.entity.npc.NpcScriptCommands;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

@Packet
public record EditorSpawnActorPacket(String category, String preset, CompoundTag props, double x, double y, double z, float yaw, boolean select)
        implements ServerboundPacket, PacketHandler {

    public static final String NPC = "npc";
    public static final String MODEL = "model";
    private static final String DEFAULT_NPC_MODEL = "player_model";

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> spawn(sender));
    }

    private void spawn(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "place an actor") || !EditorPermissions.inRange(sender, x, y, z) || !Float.isFinite(yaw)) {
            return;
        }
        ServerLevel level = sender.serverLevel();
        Vec3 position = new Vec3(x, y, z);
        Entity spawned;
        String label;
        if (NPC.equals(category)) {
            spawned = spawnNpc(level, position);
            label = spawned == null ? "" : spawned.getDisplayName().getString();
        } else if (MODEL.equals(category)) {
            spawned = spawnModel(sender, level, position);
            label = preset;
        } else {
            ActorKind kind = ActorKind.byId(category);
            if (kind == null) {
                EngineLog.channel("Editor").warn("Unknown actor kind '{}'", category);
                return;
            }
            spawned = spawnActor(level, kind, position);
            label = spawned instanceof SmeActorEntity actor ? actor.actorName() : kind.title();
        }
        if (spawned != null) {
            Network.sendToPlayer(sender, new EditorSpawnedPacket(spawned.getId(), spawned.getUUID(), label, select));
        }
    }

    private Entity spawnNpc(ServerLevel level, Vec3 position) {
        if (!preset.isEmpty()) {
            com.dimalab.storymodengine.common.entity.npc.template.NpcTemplate json =
                    com.dimalab.storymodengine.common.entity.npc.NpcDefinitionRegistry.get(preset) == null
                            ? com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.resolve(preset) : null;
            String base = json == null ? preset : json.id().getPath().substring(json.id().getPath().lastIndexOf('/') + 1);
            String instance = base;
            int index = 2;
            while (NpcLookup.resolve(level, instance) != null) {
                instance = base + "_" + index;
                index++;
            }
            return NpcScriptCommands.spawnTemplateAt(level, preset, instance, position, yaw);
        }
        NpcEntity npc = ModEntities.NPC.get().create(level);
        if (npc == null) {
            return null;
        }
        npc.moveTo(position.x, position.y, position.z, yaw, 0f);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setModelName(DEFAULT_NPC_MODEL);
        npc.setCustomName(Component.literal("NPC"));
        npc.setCustomNameVisible(true);
        level.addFreshEntity(npc);
        return npc;
    }

    private Entity spawnModel(ServerPlayer sender, ServerLevel level, Vec3 position) {
        if (ModelPhysics.resolve(preset) == null) {
            EngineLog.channel("Editor").warn("No model named '{}' — nothing spawned. Put it in resourcepacks/SME Project/assets/storymodengine/storymodengine/models/", preset).toChat(sender);
            return null;
        }
        ModelEntity prop = ModEntities.MODEL.get().create(level);
        if (prop == null) {
            return null;
        }
        prop.moveTo(position.x, position.y, position.z, 0f, 0f);
        prop.setModelName(preset);
        prop.setModelRotation(ModelEntity.yawRotation(yaw));
        prop.setModelScale(new Vector3f(1f));
        level.addFreshEntity(prop);
        return prop;
    }

    private static String baseName(ActorKind kind, SmeActorEntity actor) {
        if (kind != ActorKind.VFX) {
            return kind.id();
        }
        String effect = actor.propString("effect");
        int cut = Math.max(effect.lastIndexOf(':'), effect.lastIndexOf('/'));
        String base = effect.substring(cut + 1).replaceAll("[^A-Za-z0-9_]", "_");
        return base.isEmpty() ? kind.id() : base;
    }

    private Entity spawnActor(ServerLevel level, ActorKind kind, Vec3 position) {
        SmeActorEntity actor = ModEntities.ACTOR.get().create(level);
        if (actor == null) {
            return null;
        }
        actor.moveTo(position.x, position.y, position.z, yaw, 0f);
        actor.setKind(kind);
        CompoundTag initial = props != null && !props.isEmpty() ? props : kind.presets().get(preset);
        if (initial != null) {
            actor.setProps(initial);
        }
        actor.setActorName(ActorIndex.get(level.getServer()).uniqueName(baseName(kind, actor), actor.getUUID()));
        level.addFreshEntity(actor);
        return actor;
    }
}

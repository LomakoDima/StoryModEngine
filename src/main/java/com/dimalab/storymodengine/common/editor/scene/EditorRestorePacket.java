package com.dimalab.storymodengine.common.editor.scene;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.actor.ActorIndex;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcLookup;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Packet
public record EditorRestorePacket(int requestId, int storeId, boolean newUuids, double x, double y, double z, boolean absolute)
        implements ServerboundPacket, PacketHandler {

    private static final Pattern INDEX_SUFFIX = Pattern.compile("_\\d+$");

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "restore entities")) {
            return;
        }
        List<UUID> uuids = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        List<CompoundTag> tags = EditorSceneStore.get(sender, storeId);
        if (tags == null || tags.isEmpty()) {
            EngineLog.channel("Editor").warn("Nothing stored under {} for {} — the snapshot expired", storeId, sender.getGameProfile().getName());
            Network.sendToPlayer(sender, new EditorSceneReplyPacket(requestId, uuids, ids, List.of()));
            return;
        }
        Vec3 base = EditorSceneStore.basePoint(tags);
        Vec3 offset = absolute ? new Vec3(x - base.x, y - base.y, z - base.z) : new Vec3(x, y, z);
        Vec3 target = base.add(offset);
        if (!Double.isFinite(offset.x) || !Double.isFinite(offset.y) || !Double.isFinite(offset.z)
                || !EditorPermissions.inRange(sender, target.x, target.y, target.z)) {
            Network.sendToPlayer(sender, new EditorSceneReplyPacket(requestId, uuids, ids, List.of()));
            return;
        }
        ServerLevel level = sender.serverLevel();
        Set<String> usedNames = new HashSet<>();
        for (CompoundTag stored : tags) {
            if (!stored.contains("id")) {
                continue;
            }
            CompoundTag tag = stored.copy();
            if (offset.lengthSqr() > 0) {
                EditorSceneStore.shift(tag, offset);
            }
            if (newUuids) {
                EditorSceneStore.stripUuids(tag);
            } else if (tag.hasUUID("UUID")) {
                Entity existing = level.getEntity(tag.getUUID("UUID"));
                if (existing != null && !(existing instanceof Player)) {
                    existing.discard();
                }
            }
            Entity entity = EntityType.loadEntityRecursive(tag, level, loaded -> loaded);
            if (entity == null) {
                continue;
            }
            if (newUuids) {
                for (Entity part : entity.getSelfAndPassengers().toList()) {
                    rename(level, part, usedNames);
                }
            }
            if (!level.tryAddFreshEntityWithPassengers(entity)) {
                continue;
            }
            if (entity instanceof NpcEntity npc && !npc.scriptName().isEmpty()) {
                NpcLookup.register(level, npc.scriptName(), npc.getUUID());
            }
            uuids.add(entity.getUUID());
            ids.add(entity.getId());
        }
        Network.sendToPlayer(sender, new EditorSceneReplyPacket(requestId, uuids, ids, List.of()));
    }

    private static void rename(ServerLevel level, Entity entity, Set<String> usedNames) {
        if (entity instanceof SmeActorEntity actor) {
            String base = baseName(actor.actorName().isEmpty() ? actor.kind().id() : actor.actorName());
            ActorIndex index = ActorIndex.get(level.getServer());
            String name = base;
            int suffix = 1;
            while (index.nameTaken(name, actor.getUUID()) || usedNames.contains(name)) {
                name = base + "_" + suffix++;
            }
            usedNames.add(name);
            actor.setActorName(name);
        } else if (entity instanceof NpcEntity npc && !npc.scriptName().isEmpty()) {
            String base = baseName(npc.scriptName());
            String name = base;
            int suffix = 2;
            while (NpcLookup.resolve(level, name) != null || usedNames.contains(name)) {
                name = base + "_" + suffix++;
            }
            usedNames.add(name);
            npc.setScriptName(name);
        }
    }

    private static String baseName(String name) {
        String base = INDEX_SUFFIX.matcher(name).replaceFirst("");
        return base.isEmpty() ? name : base;
    }
}

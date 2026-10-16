package com.dimalab.storymodengine.common.entity.npc.network;

import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.ServerboundPacket;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.dimalab.storymodengine.common.editor.EditorPermissions;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.template.NpcTemplateApplier;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

@Packet
public record NpcOverridesPacket(UUID uuid, String template, String overrides, boolean respawnEquipment)
        implements ServerboundPacket, PacketHandler {

    private static final int MAX_JSON = 32767;

    @Override
    public void handle(PacketContext context) {
        ServerPlayer sender = context.sender();
        context.enqueue(() -> apply(sender));
    }

    private void apply(ServerPlayer sender) {
        if (!EditorPermissions.allowed(sender, "edit an npc")) {
            return;
        }
        Entity entity = sender.serverLevel().getEntity(uuid);
        if (!(entity instanceof NpcEntity npc) || overrides.length() > MAX_JSON) {
            return;
        }
        JsonObject parsed;
        try {
            parsed = overrides.isBlank() ? new JsonObject() : JsonParser.parseString(overrides).getAsJsonObject();
        } catch (Exception e) {
            EngineLog.channel("Npc").warn("Override NPC {} не разобран: {}", uuid, e.toString());
            return;
        }
        ResourceLocation templateId = template.isBlank() ? null : ResourceLocation.tryParse(template);
        if (templateId != null && !templateId.equals(npc.templateId())) {
            npc.setTemplateId(templateId);
            if (!npc.hasHome()) {
                npc.setHome(npc.blockPosition());
            }
        }
        npc.setOverrides(parsed);
        if (respawnEquipment) {
            npc.setAppliedEquipment("");
        }
        NpcTemplateApplier.apply(npc, false);
    }
}

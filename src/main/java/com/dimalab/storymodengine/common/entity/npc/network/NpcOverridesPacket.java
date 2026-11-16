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

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Packet
public record NpcOverridesPacket(UUID uuid, String template, String overrides, boolean respawnEquipment)
        implements ServerboundPacket, PacketHandler {

    public static final int MAX_PAYLOAD_BYTES = 30000;

    public static int payloadBytes(String template, String overrides) {
        return template.getBytes(StandardCharsets.UTF_8).length + overrides.getBytes(StandardCharsets.UTF_8).length;
    }

    public static boolean fits(String template, String overrides) {
        return payloadBytes(template, overrides) <= MAX_PAYLOAD_BYTES;
    }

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
        if (!(entity instanceof NpcEntity npc)) {
            return;
        }
        if (!fits(template, overrides)) {
            EngineLog.channel("Npc").warn("NPC override {} rejected: {} bytes, limit {}", uuid, payloadBytes(template, overrides), MAX_PAYLOAD_BYTES);
            return;
        }
        JsonObject parsed;
        try {
            parsed = overrides.isBlank() ? new JsonObject() : JsonParser.parseString(overrides).getAsJsonObject();
        } catch (Exception e) {
            EngineLog.channel("Npc").warn("NPC override {} could not be parsed: {}", uuid, e.toString());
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

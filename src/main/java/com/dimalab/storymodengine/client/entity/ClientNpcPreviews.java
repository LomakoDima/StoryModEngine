package com.dimalab.storymodengine.client.entity;

import com.dimalab.storymodengine.common.entity.ModEntities;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.network.NpcTemplateSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public final class ClientNpcPreviews {

    private static final long TICK_NANOS = 50_000_000L;

    private static final Map<String, Preview> PREVIEWS = new HashMap<>();

    private ClientNpcPreviews() {
    }

    private static final class Preview {
        private final NpcEntity entity;
        private final NpcTemplateSnapshot template;
        private final ClientLevel level;
        private final long createdAtNanos;
        private float partialTick;

        private Preview(NpcEntity entity, NpcTemplateSnapshot template, ClientLevel level) {
            this.entity = entity;
            this.template = template;
            this.level = level;
            this.createdAtNanos = System.nanoTime();
        }
    }

    @Nullable
    public static NpcEntity get(String name) {
        NpcTemplateSnapshot template = ClientNpcTemplates.get(name);
        ClientLevel level = Minecraft.getInstance().level;
        if (template == null || level == null) {
            PREVIEWS.remove(name);
            return null;
        }
        Preview preview = PREVIEWS.get(name);
        if (preview == null || !preview.template.equals(template) || preview.level != level) {
            NpcEntity npc = ModEntities.NPC.get().create(level);
            if (npc == null) {
                return null;
            }
            npc.setModelName(template.model());
            if (!template.skin().isEmpty()) {
                npc.setSkinOwner(template.skin());
            }
            npc.setScriptName(template.name());
            npc.setCustomName(Component.literal(template.displayName()));
            preview = new Preview(npc, template, level);
            PREVIEWS.put(name, preview);
        }
        preview.entity.setOnGround(true);
        long elapsed = System.nanoTime() - preview.createdAtNanos;
        preview.entity.tickCount = (int) (elapsed / TICK_NANOS);
        preview.partialTick = (elapsed % TICK_NANOS) / (float) TICK_NANOS;
        return preview.entity;
    }

    public static boolean isPreview(Entity entity) {
        return findPreview(entity) != null;
    }

    public static float partialTick(Entity entity) {
        Preview preview = findPreview(entity);
        return preview == null ? 0f : preview.partialTick;
    }

    @Nullable
    private static Preview findPreview(Entity entity) {
        for (Preview preview : PREVIEWS.values()) {
            if (preview.entity == entity) {
                return preview;
            }
        }
        return null;
    }
}

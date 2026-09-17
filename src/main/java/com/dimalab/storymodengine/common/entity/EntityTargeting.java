package com.dimalab.storymodengine.common.entity;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

public final class EntityTargeting {

    private EntityTargeting() {
    }

    public static Entity resolve(ServerLevel level, String target) {
        if (target == null || target.isEmpty()) {
            return null;
        }
        NpcEntity npc = NpcLookup.resolve(level, target);
        if (npc != null) {
            return npc;
        }
        try {
            UUID id = UUID.fromString(target);
            return level.getEntity(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

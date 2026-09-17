package com.dimalab.storymodengine.client.entity;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ClientNpcLookup {

    private ClientNpcLookup() {
    }

    @Nullable
    public static NpcEntity find(String scriptName) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || scriptName == null || scriptName.isEmpty()) {
            return null;
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof NpcEntity npc && npc.isAlive() && scriptName.equals(npc.scriptName())) {
                return npc;
            }
        }
        return null;
    }

    public static List<NpcEntity> all() {
        List<NpcEntity> result = new ArrayList<>();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return result;
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof NpcEntity npc && npc.isAlive()) {
                result.add(npc);
            }
        }
        return result;
    }
}

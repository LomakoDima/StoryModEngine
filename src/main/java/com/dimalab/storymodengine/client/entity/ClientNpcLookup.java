package com.dimalab.storymodengine.client.entity;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds NPCs loaded on the client — the client-side counterpart of the server's {@code NpcLookup}. Works because an NPC's
 * script name ({@link NpcEntity#scriptName()}) is synced entity data, so the client sees the same name a script uses.
 */
public final class ClientNpcLookup {

    private ClientNpcLookup() {
    }

    /** The loaded, living NPC with this script name, or {@code null} when none is loaded near the player. */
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

    /** Every living NPC currently loaded on the client, in the level's own order. */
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

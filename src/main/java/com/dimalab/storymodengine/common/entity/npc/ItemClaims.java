package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.common.capabilities.Capabilities;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

public final class ItemClaims {

    private ItemClaims() {
    }

    public static boolean claim(ServerLevel level, UUID item, UUID npc) {
        NpcItemClaims claims = Capabilities.get(level, ModNpcCapabilities.ITEM_CLAIMS);
        if (claims == null) {
            return true;
        }
        UUID owner = claims.claimedBy.get(item);
        if (owner != null && !owner.equals(npc)) {
            return false;
        }
        claims.claimedBy.put(item, npc);
        Capabilities.markDirty(level, ModNpcCapabilities.ITEM_CLAIMS);
        return true;
    }

    public static void release(ServerLevel level, UUID item, UUID npc) {
        NpcItemClaims claims = Capabilities.get(level, ModNpcCapabilities.ITEM_CLAIMS);
        if (claims != null && npc.equals(claims.claimedBy.get(item))) {
            claims.claimedBy.remove(item);
            Capabilities.markDirty(level, ModNpcCapabilities.ITEM_CLAIMS);
        }
    }
}

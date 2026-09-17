package com.dimalab.storymodengine.common.entity.data;

import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

public final class EntityDataAccess {

    private EntityDataAccess() {
    }

    public static CompoundTag tagFor(Entity entity, String syncMode) {
        return switch (syncMode.toLowerCase(java.util.Locale.ROOT)) {
            case "never" -> Capabilities.get(entity, EntityDataCapabilities.NEVER).tag;
            case "owner" -> Capabilities.get(entity, EntityDataCapabilities.OWNER).tag;
            case "tracking" -> Capabilities.get(entity, EntityDataCapabilities.TRACKING).tag;
            default -> null;
        };
    }

    public static void markAndSync(Entity entity, String syncMode) {
        switch (syncMode.toLowerCase(java.util.Locale.ROOT)) {
            case "never" -> Capabilities.markDirty(entity, EntityDataCapabilities.NEVER);
            case "owner" -> {
                Capabilities.markDirty(entity, EntityDataCapabilities.OWNER);
                Capabilities.sync(entity, EntityDataCapabilities.OWNER);
            }
            case "tracking" -> {
                Capabilities.markDirty(entity, EntityDataCapabilities.TRACKING);
                Capabilities.sync(entity, EntityDataCapabilities.TRACKING);
            }
            default -> EngineLog.channel("EntityData").warn("unknown sync mode '{}' (expected never/owner/tracking)", syncMode);
        }
    }

    public static CompoundTag tagContaining(Entity entity, String key) {
        CompoundTag tracking = Capabilities.get(entity, EntityDataCapabilities.TRACKING).tag;
        if (tracking.contains(key)) {
            return tracking;
        }
        CompoundTag owner = Capabilities.get(entity, EntityDataCapabilities.OWNER).tag;
        if (owner.contains(key)) {
            return owner;
        }
        CompoundTag never = Capabilities.get(entity, EntityDataCapabilities.NEVER).tag;
        return never.contains(key) ? never : null;
    }
}

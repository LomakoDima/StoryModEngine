package com.dimalab.storymodengine.common.entity.data;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;
import net.minecraft.nbt.CompoundTag;

public final class EntityDataTracking implements EntityCapability {

    public CompoundTag tag = new CompoundTag();
}

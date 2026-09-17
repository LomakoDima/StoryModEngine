package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.capabilities.annotation.Capability;
import com.dimalab.storymodengine.common.capabilities.CapabilityData;

public final class ModNpcCapabilities {

    @Capability(sync = false)
    public static final CapabilityData<NpcNameIndex> NAME_INDEX = CapabilityData.of(NpcNameIndex::new);

    @Capability(sync = false)
    public static final CapabilityData<NpcItemClaims> ITEM_CLAIMS = CapabilityData.of(NpcItemClaims::new);

    private ModNpcCapabilities() {
    }
}

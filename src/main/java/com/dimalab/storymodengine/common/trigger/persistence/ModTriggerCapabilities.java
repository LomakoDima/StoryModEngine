package com.dimalab.storymodengine.common.trigger.persistence;

import com.dimalab.storymodengine.api.capabilities.annotation.Capability;
import com.dimalab.storymodengine.common.capabilities.CapabilityData;

public final class ModTriggerCapabilities {

    @Capability(sync = false)
    public static final CapabilityData<TriggerPlayerStateData> PLAYER_STATE = CapabilityData.of(TriggerPlayerStateData::new);

    @Capability(sync = false)
    public static final CapabilityData<TriggerGlobalStateData> GLOBAL_STATE = CapabilityData.of(TriggerGlobalStateData::new);

    private ModTriggerCapabilities() {
    }
}

package com.dimalab.storymodengine.common.flow.integration.persistence;

import com.dimalab.storymodengine.common.capabilities.CapabilityData;
import com.dimalab.storymodengine.api.capabilities.annotation.Capability;

public final class ModFlowCapabilities {

    @Capability(sync = true)
    public static final CapabilityData<StoryFlowData> FLOW_DATA = CapabilityData.of(StoryFlowData::new);
}

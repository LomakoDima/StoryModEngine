package com.dimalab.storymodengine.common.scripting.persistence;

import com.dimalab.storymodengine.api.capabilities.annotation.Capability;
import com.dimalab.storymodengine.common.capabilities.CapabilityData;

public final class ScriptingCapabilities {

    @Capability
    public static final CapabilityData<StoryVariableData> PLAYER_VARS = CapabilityData.of(StoryVariableData::new);

    @Capability
    public static final CapabilityData<StoryWorldVariableData> WORLD_VARS = CapabilityData.of(StoryWorldVariableData::new);

    private ScriptingCapabilities() {
    }
}

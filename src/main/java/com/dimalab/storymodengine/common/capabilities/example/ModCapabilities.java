package com.dimalab.storymodengine.common.capabilities.example;

import com.dimalab.storymodengine.common.capabilities.CapabilityData;
import com.dimalab.storymodengine.api.capabilities.annotation.Capability;

public final class ModCapabilities {

    @Capability(sync = true)
    public static final CapabilityData<StoryPlayerData> STORY_DATA = CapabilityData.of(StoryPlayerData::new);

    @Capability
    public static final CapabilityData<StoryBlockData> BLOCK_DATA = CapabilityData.of(StoryBlockData::new);

    @Capability
    public static final CapabilityData<StoryLevelData> LEVEL_DATA = CapabilityData.of(StoryLevelData::new);
}

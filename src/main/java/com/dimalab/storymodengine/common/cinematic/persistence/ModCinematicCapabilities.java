package com.dimalab.storymodengine.common.cinematic.persistence;

import com.dimalab.storymodengine.common.capabilities.CapabilityData;
import com.dimalab.storymodengine.api.capabilities.annotation.Capability;

public final class ModCinematicCapabilities {

    @Capability
    public static final CapabilityData<CutscenePlaybackData> PLAYBACK_DATA = CapabilityData.of(CutscenePlaybackData::new);
}

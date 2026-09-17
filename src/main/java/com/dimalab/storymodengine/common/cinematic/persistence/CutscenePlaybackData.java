package com.dimalab.storymodengine.common.cinematic.persistence;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;

import java.util.Optional;

public final class CutscenePlaybackData implements EntityCapability {

    public Optional<PersistedCutscene> activeCutscene = Optional.empty();
}

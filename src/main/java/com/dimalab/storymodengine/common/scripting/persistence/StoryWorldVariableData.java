package com.dimalab.storymodengine.common.scripting.persistence;

import com.dimalab.storymodengine.api.capabilities.LevelCapability;

import java.util.HashMap;
import java.util.Map;

public final class StoryWorldVariableData implements LevelCapability {

    public Map<String, SmeValue> vars = new HashMap<>();
}

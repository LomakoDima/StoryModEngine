package com.dimalab.storymodengine.common.scripting.persistence;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;

import java.util.HashMap;
import java.util.Map;

public final class StoryVariableData implements EntityCapability {

    public Map<String, SmeValue> vars = new HashMap<>();
}

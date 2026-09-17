package com.dimalab.storymodengine.common.flow.wait;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;

import java.util.HashMap;
import java.util.Map;

public final class PersistentWaitData implements EntityCapability {

    public Map<String, Long> deadlines = new HashMap<>();
}

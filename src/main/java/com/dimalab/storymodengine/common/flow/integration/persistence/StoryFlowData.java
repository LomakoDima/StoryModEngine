package com.dimalab.storymodengine.common.flow.integration.persistence;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;
import com.dimalab.storymodengine.common.flow.FlowState;

import java.util.HashMap;
import java.util.Map;

public final class StoryFlowData implements EntityCapability {

    public Map<String, FlowState> activeFlows = new HashMap<>();
}

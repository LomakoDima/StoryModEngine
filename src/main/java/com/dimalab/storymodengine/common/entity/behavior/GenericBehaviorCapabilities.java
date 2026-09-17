package com.dimalab.storymodengine.common.entity.behavior;

import com.dimalab.storymodengine.api.capabilities.annotation.Capability;
import com.dimalab.storymodengine.common.capabilities.CapabilityData;

public final class GenericBehaviorCapabilities {

    @Capability
    public static final CapabilityData<FollowBehavior> FOLLOW = CapabilityData.of(FollowBehavior::new);

    @Capability
    public static final CapabilityData<LookAtBehavior> LOOK_AT = CapabilityData.of(LookAtBehavior::new);

    private GenericBehaviorCapabilities() {
    }
}

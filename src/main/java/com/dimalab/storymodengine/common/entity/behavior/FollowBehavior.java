package com.dimalab.storymodengine.common.entity.behavior;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;

import java.util.Optional;
import java.util.UUID;

public final class FollowBehavior implements EntityCapability {

    public Optional<UUID> targetId = Optional.empty();

    public int repathCooldown = 0;
}

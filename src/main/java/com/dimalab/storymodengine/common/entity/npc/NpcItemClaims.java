package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.capabilities.LevelCapability;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class NpcItemClaims implements LevelCapability {

    public Map<UUID, UUID> claimedBy = new HashMap<>();
}

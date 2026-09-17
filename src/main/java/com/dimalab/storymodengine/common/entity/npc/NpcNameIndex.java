package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.api.capabilities.LevelCapability;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class NpcNameIndex implements LevelCapability {

    public Map<String, UUID> byName = new HashMap<>();
}

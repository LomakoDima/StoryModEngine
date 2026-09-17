package com.dimalab.storymodengine.common.quest.persistence;

import com.dimalab.storymodengine.api.capabilities.EntityCapability;
import com.dimalab.storymodengine.common.quest.QuestProgress;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

public final class QuestProgressData implements EntityCapability {
    public Map<ResourceLocation, QuestProgress> quests = new HashMap<>();
}

package com.dimalab.storymodengine.api.quest;

import com.dimalab.storymodengine.common.flow.Flow;
import net.minecraft.resources.ResourceLocation;

public interface QuestStep {

    Flow compile(ResourceLocation questId);
}

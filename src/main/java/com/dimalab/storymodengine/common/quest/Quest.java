package com.dimalab.storymodengine.common.quest;

import net.minecraft.resources.ResourceLocation;

public final class Quest {

    private Quest() {
    }

    public static QuestDefinition.Builder define(ResourceLocation id) {
        return QuestDefinition.builder(id);
    }
}

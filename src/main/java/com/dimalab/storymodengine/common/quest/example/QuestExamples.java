package com.dimalab.storymodengine.common.quest.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.quest.Quest;
import com.dimalab.storymodengine.common.quest.QuestDefinition;
import com.dimalab.storymodengine.api.quest.annotation.AutoQuest;
import com.dimalab.storymodengine.common.quest.objective.Objective;
import com.dimalab.storymodengine.api.quest.reward.Reward;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

public final class QuestExamples {

    @AutoQuest
    public static final QuestDefinition FIND_THE_RHINO = Quest.define(id("find_the_rhino"))
            .title("Find the Rhino")
            .description("A hunter has lost his rhino — help him find and deal with it.")
            .objective(Objective.talkTo("minecraft:villager"))
            .objective(Objective.dialogue(id("village_guard")))
            .objective(Objective.kill("minecraft:zombie", 3))
            .objective(Objective.collect("minecraft:diamond", 3))
            .reward(Reward.item("minecraft:diamond", 5))
            .reward(Reward.experience(100))
            .reward(Reward.unlockQuest(id("village_trial")))
            .build();

    @AutoQuest
    public static final QuestDefinition VILLAGE_TRIAL = Quest.define(id("village_trial"))
            .title("The Village Trial")
            .description("Prove yourself to the village — donate diamonds, or go earn them.")
            .prerequisite(id("find_the_rhino"))
            .branch(ctx -> ctx.player().getInventory().countItem(Items.DIAMOND) >= 5,
                    Objective.interact("minecraft:chest"),
                    Objective.collect("minecraft:diamond", 5))
            .reward(Reward.experience(250))
            .build();

    private QuestExamples() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(StoryModEngine.MODID, path);
    }
}

package com.dimalab.storymodengine.common.entity.ai;

import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

public class NpcRandomStrollGoal extends WaterAvoidingRandomStrollGoal {

    private final NpcEntity npc;

    public NpcRandomStrollGoal(NpcEntity npc, double speedModifier) {
        super(npc, speedModifier);
        this.npc = npc;
    }

    @Override
    public boolean canUse() {
        return !npc.isScriptNavigationActive() && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return !npc.isScriptNavigationActive() && super.canContinueToUse();
    }
}

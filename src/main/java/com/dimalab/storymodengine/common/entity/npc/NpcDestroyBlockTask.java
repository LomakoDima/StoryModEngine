package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Result;
import com.dimalab.storymodengine.common.flow.Scope;
import com.dimalab.storymodengine.common.flow.Task;

public final class NpcDestroyBlockTask implements Task {

    private final String npcName;

    public NpcDestroyBlockTask(String npcName) {
        this.npcName = npcName;
    }

    @Override
    public Result tick(FlowContext context) {
        NpcEntity npc = NpcLookup.resolve(context.player().serverLevel(), npcName);
        if (npc == null) {
            return Result.FAILURE;
        }
        Long expectedGeneration = context.getVariable(Scope.INSTANCE, NpcMoveToTask.GENERATION_KEY);
        if (expectedGeneration == null || npc.movementGeneration() != expectedGeneration) {
            return Result.CANCELLED;
        }
        return npc.destroyBlockTarget() == null ? Result.SUCCESS : Result.RUNNING;
    }

    @Override
    public void cancel(FlowContext context) {
        NpcEntity npc = NpcLookup.resolve(context.player().serverLevel(), npcName);
        if (npc != null) {
            npc.setDestroyBlockTarget(null);
            npc.getNavigation().stop();
        }
    }
}

package com.dimalab.storymodengine.common.entity.npc;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Result;
import com.dimalab.storymodengine.common.flow.Scope;
import com.dimalab.storymodengine.common.flow.Task;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.phys.Vec3;

public final class NpcMoveToTask implements Task {

    public static final String GENERATION_KEY = "npc_move_to.generation";

    private static final double ARRIVAL_DISTANCE = 1.0;

    private final String npcName;
    private final Vec3 target;

    public NpcMoveToTask(String npcName, Vec3 target) {
        this.npcName = npcName;
        this.target = target;
    }

    @Override
    public Result tick(FlowContext context) {
        NpcEntity npc = NpcLookup.resolve(context.player().serverLevel(), npcName);
        if (npc == null) {
            return Result.FAILURE;
        }
        Long expectedGeneration = context.getVariable(Scope.INSTANCE, GENERATION_KEY);
        if (expectedGeneration == null || npc.movementGeneration() != expectedGeneration) {
            return Result.CANCELLED;
        }
        PathNavigation navigation = npc.getNavigation();
        if (!navigation.isDone()) {
            return Result.RUNNING;
        }
        boolean arrived = npc.distanceToSqr(target.x, target.y, target.z) <= ARRIVAL_DISTANCE * ARRIVAL_DISTANCE;
        return arrived ? Result.SUCCESS : Result.FAILURE;
    }

    @Override
    public void cancel(FlowContext context) {
        NpcEntity npc = NpcLookup.resolve(context.player().serverLevel(), npcName);
        if (npc != null) {
            npc.getNavigation().stop();
        }
    }
}

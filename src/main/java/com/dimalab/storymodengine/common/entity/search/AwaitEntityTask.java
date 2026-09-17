package com.dimalab.storymodengine.common.entity.search;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Result;
import com.dimalab.storymodengine.common.flow.Task;
import com.dimalab.storymodengine.common.scripting.ast.SmeValueType;
import com.dimalab.storymodengine.common.scripting.persistence.StoryVariableStore;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

public final class AwaitEntityTask implements Task {

    private final String targetVar;
    private final int timeoutTicks;
    private int elapsed = 0;

    public AwaitEntityTask(String targetVar, int timeoutTicks) {
        this.targetVar = targetVar;
        this.timeoutTicks = timeoutTicks;
    }

    @Override
    public Result tick(FlowContext context) {
        String raw;
        try {
            raw = StoryVariableStore.get(context.player(), targetVar, SmeValueType.STRING).stringVal();
        } catch (NullPointerException e) {
            return Result.RUNNING;
        }
        if (raw == null || raw.isEmpty()) {
            return Result.FAILURE;
        }
        UUID id;
        try {
            id = UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return Result.FAILURE;
        }
        Entity entity = context.player().serverLevel().getEntity(id);
        if (entity != null && entity.isAlive()) {
            return Result.SUCCESS;
        }
        elapsed++;
        return elapsed >= timeoutTicks ? Result.FAILURE : Result.RUNNING;
    }
}

package com.dimalab.storymodengine.common.flow.wait;

import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Result;
import com.dimalab.storymodengine.common.flow.Task;

public final class PersistentWaitTask implements Task {

    private final String name;
    private final int ticks;

    public PersistentWaitTask(String name, int ticks) {
        this.name = name;
        this.ticks = ticks;
    }

    @Override
    public Result tick(FlowContext context) {
        PersistentWaitData data = Capabilities.get(context.player(), PersistentWaitCapabilities.PERSISTENT_WAIT);
        if (data == null) {
            return Result.RUNNING;
        }
        long now = context.player().serverLevel().getGameTime();
        Long deadline = data.deadlines.get(name);
        if (deadline == null) {
            deadline = now + ticks;
            data.deadlines.put(name, deadline);
            Capabilities.markDirty(context.player(), PersistentWaitCapabilities.PERSISTENT_WAIT);
        }
        if (now >= deadline) {
            data.deadlines.remove(name);
            Capabilities.markDirty(context.player(), PersistentWaitCapabilities.PERSISTENT_WAIT);
            return Result.SUCCESS;
        }
        return Result.RUNNING;
    }
}

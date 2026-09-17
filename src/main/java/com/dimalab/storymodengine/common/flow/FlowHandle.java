package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.api.flow.FlowRunState;
import net.minecraft.resources.ResourceLocation;

public final class FlowHandle {

    private final FlowInstance instance;

    FlowHandle(FlowInstance instance) {
        this.instance = instance;
    }

    public ResourceLocation flowId() {
        return instance.flowId();
    }

    public FlowRunState state() {
        return instance.runState();
    }

    public boolean isRunning() {
        return state() == FlowRunState.RUNNING;
    }

    public boolean isPaused() {
        return state() == FlowRunState.PAUSED;
    }

    public boolean isCompleted() {
        return state() == FlowRunState.COMPLETED;
    }

    public boolean isFailed() {
        return state() == FlowRunState.FAILED;
    }

    public boolean isCancelled() {
        return state() == FlowRunState.CANCELLED;
    }

    public void pause() {
        instance.pause();
    }

    public void resume() {
        instance.resumeExecution();
    }

    public void cancel() {
        FlowManager.cancel(instance.runtime().player(), instance.flowId());
    }

    public boolean selectChoice(String transitionId) {
        return instance.selectChoice(transitionId);
    }
}

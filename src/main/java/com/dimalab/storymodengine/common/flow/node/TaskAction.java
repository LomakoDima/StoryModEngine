package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Result;
import com.dimalab.storymodengine.common.flow.Task;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.function.Supplier;

public final class TaskAction extends Node {

    private final Supplier<Task> factory;
    private Task task;
    private Exception failure;

    public TaskAction(Supplier<Task> factory) {
        this.factory = factory;
    }

    @Override
    protected void onStart(FlowContext context) {
        task = factory.get();
        applyResult(tickTask(context));
    }

    @Override
    protected void onTick(FlowContext context) {
        applyResult(tickTask(context));
    }

    @Override
    protected void onCancel(FlowContext context) {
        if (task != null) {
            task.cancel(context);
        }
    }

    private Result tickTask(FlowContext context) {
        try {
            return task.tick(context);
        } catch (Exception e) {
            EngineLog.channel("Flow").error("Task threw, treating as failure: {}", e.toString());
            failure = e;
            return Result.FAILURE;
        }
    }

    private void applyResult(Result result) {
        switch (result) {
            case SUCCESS -> complete();
            case FAILURE -> fail(failure == null ? "task failed" : "task threw " + failure);
            case CANCELLED -> fail("task was cancelled");
            case RUNNING -> {
            }
        }
    }
}

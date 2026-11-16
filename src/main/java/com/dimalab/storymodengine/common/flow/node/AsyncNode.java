package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.api.concurrent.AsyncResult;
import com.dimalab.storymodengine.common.concurrent.AsyncTask;
import com.dimalab.storymodengine.common.concurrent.integration.FlowResumeQueue;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.function.BiConsumer;
import java.util.function.Function;

public final class AsyncNode<T> extends Node {

    private final Function<FlowContext, AsyncTask<T>> starter;
    private final BiConsumer<FlowContext, T> consumer;

    private AsyncTask<T> task;

    public AsyncNode(Function<FlowContext, AsyncTask<T>> starter, BiConsumer<FlowContext, T> consumer) {
        this.starter = starter;
        this.consumer = consumer;
    }

    @Override
    protected void onStart(FlowContext context) {
        task = starter.apply(context);
        task.onComplete(result -> FlowResumeQueue.offer(() -> onSettled(context, result)));
    }

    private void onSettled(FlowContext context, AsyncResult<T> result) {
        if (state() != NodeState.RUNNING) {
            return;
        }
        if (result.isSuccess()) {
            if (consumer != null) {
                consumer.accept(context, result.value().orElse(null));
            }
            complete();
        } else {
            if (result.isFailure()) {
                EngineLog.channel("Flow").warn("AsyncNode: task failed — {}",
                        result.error().map(Throwable::getMessage).orElse("unknown"));
            }
            fail(result.isFailure() ? "async task failed: " + result.error().map(Throwable::toString).orElse("unknown") : "async task was cancelled");
        }
    }

    @Override
    protected void onCancel(FlowContext context) {
        if (task != null) {
            task.cancel();
        }
    }
}

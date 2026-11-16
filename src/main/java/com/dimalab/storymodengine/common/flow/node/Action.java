package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.function.Consumer;
import java.util.function.Function;

public final class Action extends Node {

    private final Function<FlowContext, Boolean> action;

    public Action(Consumer<FlowContext> action) {
        this.action = context -> {
            action.accept(context);
            return true;
        };
    }

    public Action(Function<FlowContext, Boolean> action) {
        this.action = action;
    }

    @Override
    protected void onStart(FlowContext context) {
        boolean success;
        try {
            success = Boolean.TRUE.equals(action.apply(context));
        } catch (Exception e) {
            EngineLog.channel("Flow").error("Action threw, treating as failure: {}", e.toString());
            fail("threw " + e);
            return;
        }
        if (success) {
            complete();
        } else {
            fail("the action reported failure");
        }
    }
}

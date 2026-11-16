package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.api.flow.Evaluator;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

public final class Condition extends Node {

    private final Evaluator<Boolean> evaluator;

    public Condition(Evaluator<Boolean> evaluator) {
        this.evaluator = evaluator;
    }

    @Override
    protected void onStart(FlowContext context) {
        boolean result;
        try {
            result = Boolean.TRUE.equals(evaluator.evaluate(context));
        } catch (Exception e) {
            EngineLog.channel("Flow").error("Condition threw, treating as failure: {}", e.toString());
            fail("condition threw " + e);
            return;
        }
        if (result) {
            complete();
        } else {
            fail("condition was false");
        }
    }
}

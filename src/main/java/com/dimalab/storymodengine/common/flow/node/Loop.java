package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.api.flow.Evaluator;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

public final class Loop extends Node {

    private static final int MAX_SPINS_PER_TICK = 10000;

    private final Evaluator<Boolean> condition;
    private final Evaluator<Long> times;
    private final Flow body;

    private Node current;
    private long remaining;

    public Loop(Evaluator<Boolean> condition, Evaluator<Long> times, Flow body) {
        this.condition = condition;
        this.times = times;
        this.body = body;
    }

    @Override
    protected void onStart(FlowContext context) {
        current = null;
        if (times != null) {
            try {
                Long count = times.evaluate(context);
                remaining = count == null ? 0 : count;
            } catch (Exception e) {
                EngineLog.channel("Flow").error("Loop count threw, treating as failure: {}", e.toString());
                fail("loop count threw " + e);
                return;
            }
        }
        spin(context);
    }

    @Override
    protected void onTick(FlowContext context) {
        if (current != null) {
            current.tick(context);
        }
        spin(context);
    }

    private void spin(FlowContext context) {
        int spins = 0;
        while (true) {
            if (current != null) {
                if (current.state() == NodeState.RUNNING) {
                    return;
                }
                if (current.state() != NodeState.COMPLETED) {
                    failFrom(current);
                    return;
                }
                current = null;
            }
            if (!shouldContinue(context)) {
                if (state() == NodeState.RUNNING) {
                    complete();
                }
                return;
            }
            if (++spins > MAX_SPINS_PER_TICK) {
                EngineLog.channel("Flow").error("Loop ran {} iterations in one tick without waiting — stopped. Add a 'wait' inside the loop.", MAX_SPINS_PER_TICK);
                fail("loop ran " + MAX_SPINS_PER_TICK + " iterations in one tick without waiting; add a 'wait' inside the loop");
                return;
            }
            current = body.instantiate();
            current.start(context);
        }
    }

    private boolean shouldContinue(FlowContext context) {
        if (times != null) {
            return remaining-- > 0;
        }
        try {
            return Boolean.TRUE.equals(condition.evaluate(context));
        } catch (Exception e) {
            EngineLog.channel("Flow").error("Loop condition threw, treating as failure: {}", e.toString());
            fail("loop condition threw " + e);
            return false;
        }
    }

    @Override
    protected void onCancel(FlowContext context) {
        if (current != null) {
            current.cancel(context);
        }
    }

    @Override
    public Node activeLeaf() {
        return state() == NodeState.RUNNING && current != null ? current.activeLeaf() : this;
    }
}

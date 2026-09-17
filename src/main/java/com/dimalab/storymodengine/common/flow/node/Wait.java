package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.FlowContext;

public final class Wait extends Node {

    private final int ticks;
    private int elapsed;

    public Wait(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        this.ticks = ticks;
    }

    @Override
    protected void onStart(FlowContext context) {
        elapsed = 0;
        if (ticks == 0) {
            complete();
        }
    }

    @Override
    protected void onTick(FlowContext context) {
        if (++elapsed >= ticks) {
            complete();
        }
    }
}

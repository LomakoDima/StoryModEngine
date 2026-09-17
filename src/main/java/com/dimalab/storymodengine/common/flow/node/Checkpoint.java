package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.logging.EngineLog;

public final class Checkpoint extends Node {

    @Override
    protected void onStart(FlowContext context) {
        EngineLog.channel("Flow").trace("Checkpoint reached");
        complete();
    }
}

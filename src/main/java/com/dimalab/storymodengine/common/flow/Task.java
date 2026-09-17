package com.dimalab.storymodengine.common.flow;

public interface Task {

    Result tick(FlowContext context);

    default void cancel(FlowContext context) {
    }
}

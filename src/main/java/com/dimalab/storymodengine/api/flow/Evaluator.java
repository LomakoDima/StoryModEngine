package com.dimalab.storymodengine.api.flow;

import com.dimalab.storymodengine.common.flow.FlowContext;
@FunctionalInterface
public interface Evaluator<T> {

    T evaluate(FlowContext context);
}

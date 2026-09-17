package com.dimalab.storymodengine.common.cinematic.track;

@FunctionalInterface
public interface Track<S> {

    S evaluate(int tick, float partialTick);
}

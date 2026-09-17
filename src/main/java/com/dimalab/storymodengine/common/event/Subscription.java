package com.dimalab.storymodengine.common.event;

@FunctionalInterface
public interface Subscription {

    void unsubscribe();
}

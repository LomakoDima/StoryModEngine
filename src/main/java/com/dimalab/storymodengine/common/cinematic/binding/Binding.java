package com.dimalab.storymodengine.common.cinematic.binding;

import com.dimalab.storymodengine.common.cinematic.CutsceneContext;

@FunctionalInterface
public interface Binding<T> {

    T resolve(CutsceneContext context);
}

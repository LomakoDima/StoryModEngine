package com.dimalab.storymodengine.common.cinematic.keyframe;

import com.dimalab.storymodengine.api.math.interp.Interpolator;

public record Keyframe<T>(int tick, T value, Interpolator<T> interpolator) {
}

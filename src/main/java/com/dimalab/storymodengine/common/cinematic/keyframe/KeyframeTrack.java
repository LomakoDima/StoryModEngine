package com.dimalab.storymodengine.common.cinematic.keyframe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class KeyframeTrack<T> {

    private final List<Keyframe<T>> keyframes;

    private KeyframeTrack(List<Keyframe<T>> keyframes) {
        this.keyframes = keyframes;
    }

    public static <T> KeyframeTrack<T> of(List<Keyframe<T>> keyframes) {
        if (keyframes.isEmpty()) {
            throw new IllegalArgumentException("A KeyframeTrack needs at least one keyframe");
        }
        List<Keyframe<T>> sorted = new ArrayList<>(keyframes);
        sorted.sort(Comparator.comparingInt(Keyframe::tick));
        return new KeyframeTrack<>(List.copyOf(sorted));
    }

    public T evaluate(int tick, float partialTick) {
        float time = tick + partialTick;

        Keyframe<T> first = keyframes.get(0);
        if (time <= first.tick()) {
            return first.value();
        }
        Keyframe<T> last = keyframes.get(keyframes.size() - 1);
        if (time >= last.tick()) {
            return last.value();
        }
        for (int i = 0; i < keyframes.size() - 1; i++) {
            Keyframe<T> a = keyframes.get(i);
            Keyframe<T> b = keyframes.get(i + 1);
            if (time >= a.tick() && time < b.tick()) {
                float localT = (time - a.tick()) / (b.tick() - a.tick());
                return a.interpolator().interpolate(a.value(), b.value(), localT);
            }
        }
        return last.value();
    }
}

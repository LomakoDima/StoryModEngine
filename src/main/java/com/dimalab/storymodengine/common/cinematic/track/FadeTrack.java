package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.common.cinematic.clip.Clip;
import com.dimalab.storymodengine.common.cinematic.state.FadeState;

import java.util.List;
import java.util.Optional;

public final class FadeTrack implements Track<Optional<FadeState>> {

    private final List<Clip<FadeState>> clips;

    public FadeTrack(List<Clip<FadeState>> clips) {
        this.clips = List.copyOf(clips);
    }

    @Override
    public Optional<FadeState> evaluate(int tick, float partialTick) {
        for (Clip<FadeState> clip : clips) {
            if (clip.isActiveAt(tick)) {
                return Optional.of(clip.evaluate(tick, partialTick));
            }
        }
        return Optional.empty();
    }
}

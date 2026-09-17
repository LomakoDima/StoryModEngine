package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.common.cinematic.actor.ActorBinding;
import com.dimalab.storymodengine.common.cinematic.keyframe.KeyframeTrack;
import com.dimalab.storymodengine.common.cinematic.state.ActorState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Optional;

public final class ActorTrack implements Track<ActorState> {

    private final ActorBinding binding;
    private final KeyframeTrack<Vector3f> position;
    private final KeyframeTrack<Quaternionf> rotation;
    private final KeyframeTrack<Boolean> visibility;
    private final boolean authoritative;

    public ActorTrack(ActorBinding binding, KeyframeTrack<Vector3f> position, KeyframeTrack<Quaternionf> rotation,
                       KeyframeTrack<Boolean> visibility, boolean authoritative) {
        this.binding = binding;
        this.position = position;
        this.rotation = rotation;
        this.visibility = visibility;
        this.authoritative = authoritative;
    }

    public ActorBinding binding() {
        return binding;
    }

    public boolean authoritative() {
        return authoritative;
    }

    @Override
    public ActorState evaluate(int tick, float partialTick) {
        return new ActorState(
                position == null ? Optional.empty() : Optional.of(position.evaluate(tick, partialTick)),
                rotation == null ? Optional.empty() : Optional.of(rotation.evaluate(tick, partialTick)),
                visibility == null ? Optional.empty() : Optional.of(visibility.evaluate(tick, partialTick)));
    }
}

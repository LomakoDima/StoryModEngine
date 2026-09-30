package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.keyframe.KeyframeTrack;
import com.dimalab.storymodengine.common.cinematic.state.CameraState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CameraTrack implements CameraSource {

    private final KeyframeTrack<Vector3f> position;
    private final KeyframeTrack<Quaternionf> rotation;
    private final KeyframeTrack<Float> fov;
    private final KeyframeTrack<Float> roll;
    private final LookAt lookAt;

    public CameraTrack(KeyframeTrack<Vector3f> position, KeyframeTrack<Quaternionf> rotation,
                        KeyframeTrack<Float> fov, KeyframeTrack<Float> roll, LookAt lookAt) {
        this.position = position;
        this.rotation = rotation;
        this.fov = fov;
        this.roll = roll;
        this.lookAt = lookAt;
    }

    @Override
    public LookAt lookAt() {
        return lookAt;
    }

    @Override
    public CameraState evaluate(int tick, float partialTick) {
        return new CameraState(
                position.evaluate(tick, partialTick),
                rotation.evaluate(tick, partialTick),
                fov.evaluate(tick, partialTick),
                roll.evaluate(tick, partialTick));
    }
}

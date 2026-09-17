package com.dimalab.storymodengine.common.cinematic.state;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Optional;

public record ActorState(Optional<Vector3f> position, Optional<Quaternionf> rotation, Optional<Boolean> visible) {
}

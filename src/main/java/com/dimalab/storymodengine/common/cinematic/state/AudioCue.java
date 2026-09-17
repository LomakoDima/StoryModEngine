package com.dimalab.storymodengine.common.cinematic.state;

import net.minecraft.sounds.SoundEvent;
import org.joml.Vector3f;

public record AudioCue(SoundEvent sound, float volume, float pitch, Vector3f position) {
}

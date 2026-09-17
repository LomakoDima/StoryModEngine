package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.common.cinematic.state.AudioCue;
import net.minecraft.sounds.SoundEvent;
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;

public final class AudioTrack implements Track<Optional<AudioCue>> {

    private final List<Cue> cues;

    public AudioTrack(List<Cue> cues) {
        this.cues = List.copyOf(cues);
    }

    @Override
    public Optional<AudioCue> evaluate(int tick, float partialTick) {
        for (Cue cue : cues) {
            if (cue.tick() == tick) {
                return Optional.of(new AudioCue(cue.sound(), cue.volume(), cue.pitch(), cue.position()));
            }
        }
        return Optional.empty();
    }

    public record Cue(int tick, SoundEvent sound, float volume, float pitch, Vector3f position) {

        public Cue(int tick, SoundEvent sound, float volume, float pitch) {
            this(tick, sound, volume, pitch, null);
        }
    }
}

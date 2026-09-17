package com.dimalab.storymodengine.client.cinematic;

import com.dimalab.storymodengine.common.cinematic.state.AudioCue;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.joml.Vector3f;

final class AudioApplier {

    private AudioApplier() {
    }

    static void play(AudioCue cue) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        Vector3f position = cue.position();
        if (position == null) {
            minecraft.player.playSound(cue.sound(), cue.volume(), cue.pitch());
        } else if (minecraft.level != null) {
            minecraft.level.playLocalSound(position.x, position.y, position.z,
                    cue.sound(), SoundSource.PLAYERS, cue.volume(), cue.pitch(), false);
        }
    }
}

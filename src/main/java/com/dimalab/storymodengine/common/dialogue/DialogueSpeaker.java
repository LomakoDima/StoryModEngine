package com.dimalab.storymodengine.common.dialogue;

import net.minecraft.resources.ResourceLocation;

public record DialogueSpeaker(String id, String displayName, ResourceLocation portrait, int nameColor,
                              ResourceLocation typingSound, float typingPitch) {

    public DialogueSpeaker(String id, String displayName, int nameColor) {
        this(id, displayName, null, nameColor);
    }

    public DialogueSpeaker(String id, String displayName, ResourceLocation portrait, int nameColor) {
        this(id, displayName, portrait, nameColor, null, 1f);
    }
}

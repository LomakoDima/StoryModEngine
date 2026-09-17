package com.dimalab.storymodengine.common.dialogue;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class DialogueSpeakerRegistry {

    private static final Map<String, DialogueSpeaker> SPEAKERS = new ConcurrentHashMap<>();

    private DialogueSpeakerRegistry() {
    }

    public static void register(DialogueSpeaker speaker) {
        SPEAKERS.put(speaker.id(), speaker);
    }

    public static DialogueSpeaker get(String speakerId) {
        return SPEAKERS.get(speakerId);
    }
}

package com.dimalab.storymodengine.common.dialogue.registry;

import com.dimalab.storymodengine.common.dialogue.DialogueDefinition;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class DialogueRegistry {

    private static final Map<ResourceLocation, DialogueDefinition> DIALOGUES = new ConcurrentHashMap<>();

    private DialogueRegistry() {
    }

    public static void register(DialogueDefinition definition) {
        DIALOGUES.put(definition.id(), definition);
    }

    public static void unregister(ResourceLocation id) {
        DIALOGUES.remove(id);
    }

    public static java.util.Set<ResourceLocation> ids() {
        return java.util.Set.copyOf(DIALOGUES.keySet());
    }

    public static DialogueDefinition get(ResourceLocation id) {
        return DIALOGUES.get(id);
    }
}

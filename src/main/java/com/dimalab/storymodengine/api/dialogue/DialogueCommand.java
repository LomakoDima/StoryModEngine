package com.dimalab.storymodengine.api.dialogue;

import com.dimalab.storymodengine.common.dialogue.DialogueContext;
import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.cinematic.titlecard.TitleCard;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.function.Consumer;

@FunctionalInterface
public interface DialogueCommand {

    void execute(DialogueContext context);

    static DialogueCommand of(Consumer<DialogueContext> action) {
        return action::accept;
    }

    static DialogueCommand playCutscene(ResourceLocation cutsceneId) {
        return context -> {
            CutsceneDefinition definition = CutsceneRegistry.get(cutsceneId);
            if (definition == null) {
                EngineLog.channel("Dialogue").warn("playCutscene: no cutscene registered under {}", cutsceneId);
                return;
            }
            CinematicManager.play(context.player(), definition, Map.of());
        };
    }

    static DialogueCommand showTitleCard(TitleCard titleCard) {
        return context -> CinematicManager.playTitleCard(context.player(), titleCard);
    }

    static DialogueCommand startFlow(ResourceLocation flowId) {
        return context -> FlowManager.start(flowId, context.player());
    }

    static DialogueCommand closeDialogue() {
        return DialogueContext::close;
    }
}

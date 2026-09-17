package com.dimalab.storymodengine.common.quest.objective;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.quest.QuestStep;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiPredicate;

public interface Objective extends QuestStep {

    String id();

    String description();

    default int requiredCount() {
        return 1;
    }

    static Objective kill(ResourceLocation entityTypeId, int count) {
        return new KillObjective(entityTypeId, count);
    }

    static Objective kill(String entityTypeId, int count) {
        return kill(parse(entityTypeId), count);
    }

    static Objective collect(ResourceLocation itemId, int count) {
        return new CollectObjective(itemId, count);
    }

    static Objective collect(String itemId, int count) {
        return collect(parse(itemId), count);
    }

    static Objective talkTo(ResourceLocation entityTypeId) {
        return new TalkToObjective(entityTypeId);
    }

    static Objective talkTo(String entityTypeId) {
        return talkTo(parse(entityTypeId));
    }

    static Objective interact(ResourceLocation blockId) {
        return new InteractObjective(blockId);
    }

    static Objective interact(String blockId) {
        return interact(parse(blockId));
    }

    static Objective location(BlockPos pos, double radius) {
        return new LocationObjective(pos, radius);
    }

    static Objective findEntity(ResourceLocation entityTypeId, double radius) {
        return new FindEntityObjective(entityTypeId, radius);
    }

    static Objective findEntity(String entityTypeId, double radius) {
        return findEntity(parse(entityTypeId), radius);
    }

    static Objective dialogue(ResourceLocation dialogueId) {
        return new DialogueObjective(dialogueId);
    }

    static Objective dialogue(String dialogueId) {
        return dialogue(parse(dialogueId));
    }

    static Objective quest(ResourceLocation otherQuestId) {
        return new QuestCompletionObjective(otherQuestId);
    }

    static Objective quest(String otherQuestId) {
        return quest(parse(otherQuestId));
    }

    static <E extends Event> Objective event(String id, String description, Class<E> eventType, BiPredicate<ServerPlayer, E> matches) {
        return new EventObjective<>(id, description, eventType, matches, 1);
    }

    static <E extends Event> Objective event(String id, String description, Class<E> eventType, BiPredicate<ServerPlayer, E> matches, int count) {
        return new EventObjective<>(id, description, eventType, matches, count);
    }

    private static ResourceLocation parse(String id) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null) {
            throw new IllegalArgumentException("Not a valid namespaced id: '" + id + "' — expected 'namespace:path'");
        }
        return parsed;
    }
}

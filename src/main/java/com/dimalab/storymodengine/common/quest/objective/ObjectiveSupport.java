package com.dimalab.storymodengine.common.quest.objective;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.api.quest.ObjectiveState;
import com.dimalab.storymodengine.common.quest.persistence.QuestProgressStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

final class ObjectiveSupport {

    private ObjectiveSupport() {
    }

    static <E extends Event> Flow waitFor(ResourceLocation questId, Objective self, Class<E> eventType,
                                           BiPredicate<ServerPlayer, E> matches, ToIntFunction<E> progressDelta) {
        return Flow.sequence(
                Flow.action(ctx -> QuestProgressStore.setObjectiveState(ctx.player(), questId, self.id(), ObjectiveState.ACTIVE)),
                Flow.waitForEvent(eventType, (ctx, event) -> {
                    if (!matches.test(ctx.player(), event)) {
                        return false;
                    }
                    int total = QuestProgressStore.incrementObjective(
                            ctx.player(), questId, self.id(), progressDelta.applyAsInt(event), self.requiredCount());
                    return total >= self.requiredCount();
                }),
                Flow.action(ctx -> QuestProgressStore.completeObjective(ctx.player(), questId, self.id(), self.requiredCount()))
        );
    }

    static <E extends Event> Flow waitFor(ResourceLocation questId, Objective self, Class<E> eventType, BiPredicate<ServerPlayer, E> matches) {
        return waitFor(questId, self, eventType, matches, event -> 1);
    }

    static String sanitize(ResourceLocation id) {
        return id.getNamespace() + "_" + id.getPath().replace('/', '_');
    }
}

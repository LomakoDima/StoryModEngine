package com.dimalab.storymodengine.common.quest;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class QuestHandle {

    private final ServerPlayer player;
    private final ResourceLocation questId;

    QuestHandle(ServerPlayer player, ResourceLocation questId) {
        this.player = player;
        this.questId = questId;
    }

    public ResourceLocation questId() {
        return questId;
    }

    public boolean isActive() {
        return QuestSystem.isActive(player, questId);
    }

    public boolean isCompleted() {
        return QuestSystem.isCompleted(player, questId);
    }

    public QuestProgress progress() {
        return QuestSystem.progress(player, questId);
    }
}

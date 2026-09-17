package com.dimalab.storymodengine.client.quest;

import com.dimalab.storymodengine.client.ui.hud.builtin.ClientQuestToasts;

public final class QuestToast {

    private QuestToast() {
    }

    public static void show(String message) {
        ClientQuestToasts.push(message);
    }
}

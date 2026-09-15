package com.dimalab.storymodengine.client.quest;

import com.dimalab.storymodengine.client.ui.hud.builtin.ClientQuestToasts;

/**
 * Displays a pre-formatted quest notification — {@code QuestToastPacket}'s own handler, split into its own small class
 * rather than inlined there so it stays trivially swappable. The message becomes a toast in the HUD
 * ({@code client.ui.hud.builtin.QuestToastHud}) that slides in, stays a few seconds and slides out. Purely display —
 * decides nothing (see the design doc §11).
 */
public final class QuestToast {

    private QuestToast() {
    }

    public static void show(String message) {
        ClientQuestToasts.push(message);
    }
}

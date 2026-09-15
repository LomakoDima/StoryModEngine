package com.dimalab.storymodengine.client.dialogue;

import com.dimalab.storymodengine.api.dialogue.DialogueMode;
import com.dimalab.storymodengine.client.ui.hud.builtin.ClientDialogueHud;
import com.dimalab.storymodengine.common.dialogue.DialogueChoice;
import com.dimalab.storymodengine.common.dialogue.DialogueChoiceGroup;
import com.dimalab.storymodengine.common.dialogue.DialogueDefinition;
import com.dimalab.storymodengine.common.dialogue.DialogueEntry;
import com.dimalab.storymodengine.common.dialogue.DialogueLine;
import com.dimalab.storymodengine.common.dialogue.network.DialogueStepPacket;
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * The single client-side driver reacting to dialogue packets — hands each step to the dialogue HUD
 * ({@code client.ui.hud.builtin.ClientDialogueHud}): a line to show while the player keeps playing, or the choices to
 * offer under it, picked with the mouse or the keyboard without opening a screen.
 */
public final class ClientDialoguePlayer {

    private ClientDialoguePlayer() {
    }

    public static void onStep(DialogueStepPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            EngineLog.channel("Dialogue").warn("Received a dialogue step with no local player yet");
            return;
        }

        DialogueDefinition definition = DialogueRegistry.get(packet.dialogueId());
        DialogueEntry entry = resolveEntry(definition, packet.nodeId(), packet.entryIndex());

        if (entry instanceof DialogueLine line) {
            ClientDialogueHud.showLine(packet.dialogueId(), line, DialogueStyle.forMode(line.mode() != null ? line.mode() : DialogueMode.NORMAL));
        } else if (entry instanceof DialogueChoiceGroup group) {
            List<DialogueChoice> visible = new ArrayList<>();
            for (DialogueChoice choice : group.choices()) {
                if (packet.availableChoiceIds().contains(choice.id())) {
                    visible.add(choice);
                }
            }
            ClientDialogueHud.showChoices(packet.dialogueId(), visible);
        } else {
            EngineLog.channel("Dialogue").warn(
                    "Dialogue step for {} points at an unresolvable entry (node={}, index={}) — nothing to show",
                    packet.dialogueId(), packet.nodeId(), packet.entryIndex());
        }
    }

    public static void onStop() {
        ClientDialogueHud.hide();
    }

    private static DialogueEntry resolveEntry(DialogueDefinition definition, String nodeId, int entryIndex) {
        if (definition == null || definition.node(nodeId) == null) {
            return null;
        }
        List<DialogueEntry> entries = definition.node(nodeId).entries();
        return entryIndex >= 0 && entryIndex < entries.size() ? entries.get(entryIndex) : null;
    }
}

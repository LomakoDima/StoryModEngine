package com.dimalab.storymodengine.client.ui.hud.builtin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.api.quest.ObjectiveState
import com.dimalab.storymodengine.api.quest.QuestState
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hud.HudAlignment
import com.dimalab.storymodengine.client.ui.hud.HudAnchor
import com.dimalab.storymodengine.client.ui.hud.UiHudDefinition
import com.dimalab.storymodengine.client.ui.hud.UiHudLayer
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.common.capabilities.Capabilities
import com.dimalab.storymodengine.common.quest.QuestRegistry
import com.dimalab.storymodengine.common.quest.persistence.ModQuestCapabilities
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft

internal val QuestTrackerHudDefinition = UiHudDefinition("storymodengine:quest_tracker", UiHudLayer.HUD, order = 0) { QuestTrackerHud() }

private data class TrackedQuest(val id: String, val title: String, val objectives: List<String>)

/**
 * The active quests and their open objectives, top-left — read from the client's copy of the quest progress the
 * capability sync delivers, exactly what the old `QuestTrackerOverlay` read. Decides nothing, sends nothing.
 */
@Composable
private fun QuestTrackerHud() {
    var quests by remember { mutableStateOf(emptyList<TrackedQuest>()) }
    LaunchedEffect(Unit) {
        // The progress data is not Compose state, so it is sampled each frame and written only when it changed.
        while (isActive) {
            withFrameNanos { }
            val next = activeQuests()
            if (next != quests) {
                quests = next
            }
        }
    }
    if (quests.isEmpty()) {
        return
    }
    HudAnchor(HudAlignment.TOP_LEFT) {
        Column(modifier = Modifier.padding(7f, 5f).gap(5f).borderRadius(6f).background(0x8A101218.toInt())) {
            for (quest in quests) {
                key(quest.id) {
                    Column(modifier = Modifier.gap(1f)) {
                        Text(quest.title, modifier = Modifier.foreground(0xFFFFE066.toInt()).fontStyle(bold = true).textWrap(false))
                        for (objective in quest.objectives) {
                            Text("- $objective", modifier = Modifier.foreground(0xFFCCD2DC.toInt()).textWrap(false))
                        }
                    }
                }
            }
        }
    }
}

private fun activeQuests(): List<TrackedQuest> {
    val player = Minecraft.getInstance().player ?: return emptyList()
    val data = Capabilities.get(player, ModQuestCapabilities.PROGRESS_DATA) ?: return emptyList()
    val result = ArrayList<TrackedQuest>()
    for ((id, progress) in data.quests) {
        if (progress.state() != QuestState.ACTIVE) {
            continue
        }
        val quest = QuestRegistry.get(id)
        val objectives = ArrayList<String>()
        if (quest != null) {
            for (objective in quest.objectives()) {
                val state = progress.objectiveStates().getOrDefault(objective.id(), ObjectiveState.INACTIVE)
                if (state == ObjectiveState.INACTIVE || state == ObjectiveState.COMPLETED) {
                    continue
                }
                val count = progress.objectiveProgress().getOrDefault(objective.id(), 0)
                objectives += "${objective.description()} ($count/${objective.requiredCount()})"
            }
        }
        result += TrackedQuest(id.toString(), quest?.title() ?: id.toString(), objectives)
    }
    return result
}

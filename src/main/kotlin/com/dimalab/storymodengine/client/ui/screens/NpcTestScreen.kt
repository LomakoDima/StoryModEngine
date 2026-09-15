package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.entity.ClientNpcLookup
import com.dimalab.storymodengine.client.entity.ClientNpcTemplates
import com.dimalab.storymodengine.client.model.LazyModelLoader
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Entity
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Npc
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiEntityRotation
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.opacity
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.pressed
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.common.entity.npc.NpcEntity

/**
 * Example/reference content, not part of the framework — NPCs in the UI, always drawn by the NPC renderer.
 *
 * Top left: the first loaded NPC following the mouse and turned by dragging (by script name when it has one). Top right:
 * the same NPC playing a clip chosen from its own model's clips, in the portrait only — the NPC in the world must carry
 * on unchanged. Bottom left: an NPC shown from its script template, which is how a character that is not loaded nearby
 * appears. Bottom right: the same portrait inside a scrolling list, at half opacity and scaled up.
 */
@UiScreen("npc_test")
fun defineNpcTest(): UiScreenDefinition = UiScreenDefinition(
    id = "npc_test",
    closeOnEscape = true,
    content = {
        var rescan by remember { mutableStateOf(0) }
        val npcs = remember(rescan) { ClientNpcLookup.all() }
        val templates = remember(rescan) { ClientNpcTemplates.all().map { it.name() } }
        val first = npcs.firstOrNull()
        val clips = remember(first, rescan) { first?.let { clipNamesOf(it) } ?: emptyList() }
        var clip by remember { mutableStateOf<String?>(null) }
        var template by remember { mutableStateOf<String?>(null) }
        val shownTemplate = template ?: templates.firstOrNull()

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .background(0xE01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(6f),
            ) {
                Row(modifier = Modifier.gap(10f)) {
                    Text("${npcs.size} NPC loaded, ${templates.size} template(s)", modifier = Modifier.fontSize(9f).foreground(0xFFF5A524.toInt()))
                    button("rescan") { rescan++ }
                }
                if (first == null) {
                    caption("No NPC is loaded nearby — spawn one from a script (npc_spawn) and press rescan.")
                }

                Row(modifier = Modifier.gap(16f)) {
                    Column(modifier = Modifier.gap(4f)) {
                        caption("live: follows mouse  |  drag")
                        Row(modifier = Modifier.gap(6f)) {
                            if (first != null) {
                                portrait(first)
                                portrait(first, rotation = UiEntityRotation.Drag())
                            }
                        }
                    }
                    Column(modifier = Modifier.gap(4f)) {
                        caption("clip in the portrait only: ${clip ?: "none"}")
                        Row(modifier = Modifier.gap(6f)) {
                            if (first != null) {
                                portrait(first, clip = clip)
                            }
                            Column(modifier = Modifier.gap(2f)) {
                                button("none") { clip = null }
                                if (first != null && clips.isEmpty()) {
                                    caption("this model has no clips")
                                }
                                for (name in clips.take(5)) {
                                    button(name) { clip = name }
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.gap(16f)) {
                    Column(modifier = Modifier.gap(4f)) {
                        caption("from its template: ${shownTemplate ?: "no templates received"}")
                        Row(modifier = Modifier.gap(6f)) {
                            if (shownTemplate != null) {
                                Npc(shownTemplate, modifier = portraitBox())
                            }
                            Column(modifier = Modifier.gap(2f)) {
                                for (name in templates.take(5)) {
                                    button(name) { template = name }
                                }
                            }
                        }
                    }
                    Column(modifier = Modifier.gap(4f)) {
                        caption("in a scroll list  |  50%  |  scaled 1.2")
                        Row(modifier = Modifier.gap(10f)) {
                            if (first != null) {
                                Column(
                                    modifier = Modifier
                                        .size(UiLength.Px(50f), UiLength.Px(64f))
                                        .scrollable()
                                        .background(0xFF151A21.toInt())
                                        .borderRadius(4f)
                                        .gap(4f),
                                ) {
                                    portrait(first)
                                    portrait(first, rotation = UiEntityRotation.Fixed(yaw = 40f))
                                }
                                portrait(first, modifier = Modifier.opacity(0.5f))
                                Box(modifier = Modifier.padding(6f, 8f)) {
                                    portrait(first, modifier = Modifier.scale(1.2f))
                                }
                            }
                        }
                    }
                }
            }
        }
    },
)

/** The clip names the NPC's own model carries, or none while the model is still loading. */
private fun clipNamesOf(npc: NpcEntity): List<String> =
    LazyModelLoader.resolveOrRequestByName(npc.modelName())?.animations()?.map { it.name() } ?: emptyList()

/** By script name when the NPC has one — the way a screen would normally address it — otherwise by the entity itself. */
@Composable
private fun portrait(
    npc: NpcEntity,
    rotation: UiEntityRotation = UiEntityRotation.FollowMouse,
    clip: String? = null,
    modifier: Modifier = Modifier,
) {
    val look = portraitBox().then(modifier)
    if (npc.scriptName().isNotEmpty()) {
        Npc(npc.scriptName(), rotation = rotation, clip = clip, modifier = look)
    } else {
        Entity(npc, rotation = rotation, clip = clip, modifier = look)
    }
}

private fun portraitBox(): Modifier = Modifier
    .size(UiLength.Px(40f), UiLength.Px(64f))
    .background(0xFF151A21.toInt())
    .borderRadius(4f)

@Composable
private fun caption(text: String) {
    Text(text, modifier = Modifier.fontSize(8f).foreground(0xFF9AA4B2.toInt()))
}

@Composable
private fun button(label: String, action: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(6f, 3f)
            .background(0xFF2E3440.toInt())
            .border(1f, 0xFF4C566A.toInt(), radius = 3f)
            .hovered { background(0xFF5E81AC.toInt()) }
            .pressed { background(0xFF88C0D0.toInt()) }
            .onClick { action() },
    ) {
        Text(label, modifier = Modifier.fontSize(8f))
    }
}

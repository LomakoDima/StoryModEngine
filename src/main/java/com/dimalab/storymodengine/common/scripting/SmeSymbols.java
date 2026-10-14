package com.dimalab.storymodengine.common.scripting;

import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.quest.QuestRegistry;
import com.dimalab.storymodengine.common.scripting.ast.ContainerDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueEntryNode;
import com.dimalab.storymodengine.common.scripting.ast.DialogueNodeNode;
import com.dimalab.storymodengine.common.scripting.ast.LineEntryNode;
import com.dimalab.storymodengine.common.scripting.ast.NpcDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.QuestDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SequenceDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.ShopDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeNode;
import com.dimalab.storymodengine.common.scripting.ast.SourcePos;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;
import com.dimalab.storymodengine.common.scripting.ast.TradeDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.TriggerDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.VarDeclNode;
import com.dimalab.storymodengine.common.scripting.command.StoryCommandRegistry;
import com.dimalab.storymodengine.common.scripting.registry.EventNameRegistry;
import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SmeSymbols {

    public static final String STORY = "story";
    public static final String DIALOGUE = "dialogue";
    public static final String NODE = "node";
    public static final String QUEST = "quest";
    public static final String TRIGGER = "trigger";
    public static final String SEQUENCE = "sequence";
    public static final String VAR = "var";
    public static final String NPC = "npc";
    public static final String SHOP = "shop";
    public static final String CONTAINER = "container";
    public static final String TRADE = "trade";
    public static final String SPEAKER = "speaker";
    public static final String CUTSCENE = "cutscene";
    public static final String COMMAND = "command";
    public static final String EVENT = "event";
    public static final String ZONE = "zone";
    public static final String ITEM = "item";

    private static final String DEFAULT_NAMESPACE = "storymodengine";

    private SmeSymbols() {
    }

    public record Symbol(String kind, String name, String detail, String file, int line, int column) {

        public boolean local() {
            return line > 0;
        }
    }

    public static List<Symbol> local(String file, List<StoryNode> stories) {
        List<Symbol> out = new ArrayList<>();
        Set<String> speakers = new HashSet<>();
        for (StoryNode story : stories) {
            add(out, STORY, story.id(), "", file, story.pos());
            for (SmeNode node : story.declarations()) {
                if (node instanceof DialogueDeclNode d) {
                    add(out, DIALOGUE, d.id(), "", file, d.pos());
                    for (DialogueNodeNode dialogueNode : d.nodes()) {
                        if (dialogueNode.nodeId() != null) add(out, NODE, dialogueNode.nodeId(), d.id(), file, dialogueNode.pos());
                        for (DialogueEntryNode entry : dialogueNode.entries()) {
                            if (entry instanceof LineEntryNode line && line.speaker() != null && speakers.add(line.speaker())) {
                                add(out, SPEAKER, line.speaker(), "", file, line.pos());
                            }
                        }
                    }
                } else if (node instanceof QuestDeclNode q) {
                    add(out, QUEST, q.id(), q.title() == null ? "" : q.title(), file, q.pos());
                } else if (node instanceof TriggerDeclNode t) {
                    add(out, TRIGGER, t.id(), "", file, t.pos());
                } else if (node instanceof SequenceDeclNode s && s.id() != null) {
                    add(out, SEQUENCE, s.id(), "", file, s.pos());
                } else if (node instanceof VarDeclNode v) {
                    add(out, VAR, v.name(), v.initial() == null ? "" : String.valueOf(v.initial().value()), file, v.pos());
                } else if (node instanceof NpcDeclNode n) {
                    add(out, NPC, n.name(), n.model() == null ? "" : n.model(), file, n.pos());
                } else if (node instanceof ShopDeclNode s) {
                    add(out, SHOP, s.name(), "", file, s.pos());
                } else if (node instanceof ContainerDeclNode c) {
                    add(out, CONTAINER, c.name(), "", file, c.pos());
                } else if (node instanceof TradeDeclNode t) {
                    add(out, TRADE, t.name(), "", file, t.pos());
                } else if (node instanceof com.dimalab.storymodengine.common.scripting.ast.ItemDeclNode i) {
                    add(out, ITEM, i.id(), String.join(", ", i.handlers().keySet()), file, i.pos());
                }
            }
        }
        return out;
    }

    public static List<Symbol> project(String file, Map<String, String> owners) {
        List<Symbol> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Map.Entry<String, String> entry : owners.entrySet()) {
            if (file.equals(entry.getValue())) continue;
            int split = entry.getKey().indexOf(':');
            if (split < 0) continue;
            String kind = entry.getKey().substring(0, split);
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey().substring(split + 1));
            if (id == null) continue;
            String name = shortName(id);
            if (seen.add(kind + ":" + name)) out.add(new Symbol(kind, name, "", entry.getValue(), 0, 0));
        }
        for (ResourceLocation id : DialogueRegistry.ids()) {
            String name = shortName(id);
            if (seen.add(DIALOGUE + ":" + name)) out.add(new Symbol(DIALOGUE, name, "json", "", 0, 0));
        }
        for (ResourceLocation id : QuestRegistry.all().keySet()) {
            String name = shortName(id);
            if (seen.add(QUEST + ":" + name)) out.add(new Symbol(QUEST, name, "json", "", 0, 0));
        }
        for (ResourceLocation id : CutsceneRegistry.ids()) {
            out.add(new Symbol(CUTSCENE, shortName(id), id.toString(), "", 0, 0));
        }
        for (Map.Entry<String, StoryCommandRegistry.CommandHandle> command : StoryCommandRegistry.all().entrySet()) {
            out.add(new Symbol(COMMAND, command.getKey(), command.getValue().signature(), "", 0, 0));
        }
        for (String event : EventNameRegistry.names()) {
            out.add(new Symbol(EVENT, event, "", "", 0, 0));
        }
        for (String zone : ZoneRegistry.names()) {
            out.add(new Symbol(ZONE, zone, "", "", 0, 0));
        }
        return out;
    }

    public static String shortName(ResourceLocation id) {
        return DEFAULT_NAMESPACE.equals(id.getNamespace()) ? id.getPath() : id.toString();
    }

    private static void add(List<Symbol> out, String kind, String name, String detail, String file, SourcePos pos) {
        if (name == null || name.isEmpty()) return;
        out.add(new Symbol(kind, name, detail, file, Math.max(1, pos.line()), Math.max(1, pos.column())));
    }
}

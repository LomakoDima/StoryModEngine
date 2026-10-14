package com.dimalab.storymodengine.common.scripting.registry;

import com.dimalab.storymodengine.common.scripting.ast.DialogueDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.ItemDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.QuestDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SequenceDeclNode;
import com.dimalab.storymodengine.common.scripting.ast.SmeNode;
import com.dimalab.storymodengine.common.scripting.ast.StoryNode;
import com.dimalab.storymodengine.common.scripting.ast.TriggerDeclNode;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class SmeSourceRegistry {

    private static final Map<String, String> OWNERS = new ConcurrentHashMap<>();

    private SmeSourceRegistry() {
    }

    public static void reset() {
        OWNERS.clear();
    }

    public static Map<String, String> snapshot() {
        return new HashMap<>(OWNERS);
    }

    public static void restore(Map<String, String> snapshot) {
        OWNERS.clear();
        OWNERS.putAll(snapshot);
    }

    public static void claim(String kind, ResourceLocation id, String file) {
        OWNERS.putIfAbsent(key(kind, id), file);
    }

    public static String ownerFile(String kind, ResourceLocation id) {
        return OWNERS.get(key(kind, id));
    }

    public static boolean isDeclared(String kind, ResourceLocation id) {
        return OWNERS.containsKey(key(kind, id));
    }

    public static void claimAll(String file, StoryNode story) {
        for (SmeNode decl : story.declarations()) {
            if (decl instanceof DialogueDeclNode d) {
                claim("dialogue", ScriptingRegistryFacade.storyId(d.id()), file);
            } else if (decl instanceof QuestDeclNode q) {
                claim("quest", ScriptingRegistryFacade.storyId(q.id()), file);
            } else if (decl instanceof TriggerDeclNode t) {
                claim("trigger", ScriptingRegistryFacade.storyId(t.id()), file);
            } else if (decl instanceof SequenceDeclNode s && s.id() != null) {
                claim("sequence", ScriptingRegistryFacade.storyId(s.id()), file);
            } else if (decl instanceof ItemDeclNode i) {
                claim("item", ScriptingRegistryFacade.storyId(i.id()), file);
            }
        }
    }

    private static String key(String kind, ResourceLocation id) {
        return kind + ":" + id;
    }
}

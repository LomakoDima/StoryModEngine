package com.dimalab.storymodengine.common.dialogue.json;

import com.dimalab.storymodengine.common.dialogue.DialogueDefinition;
import com.dimalab.storymodengine.common.dialogue.registry.DialogueRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;

public final class DialogueJsonLoader extends SimpleJsonResourceReloadListener {

    public DialogueJsonLoader() {
        super(new Gson(), "storymodengine/dialogues");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager resourceManager, ProfilerFiller profiler) {
        int loaded = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : resources.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                DialogueDefinition definition = parse(id, entry.getValue().getAsJsonObject());
                DialogueRegistry.register(definition);
                loaded++;
            } catch (Exception e) {
                EngineLog.channel("Dialogue").error("Failed to parse dialogue '" + id + "' — skipping", e);
            }
        }
        EngineLog.channel("Dialogue").info("[JSON] Loaded {} dialogue(s) from data packs", loaded);
    }

    private static boolean hasNonNull(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull();
    }

    public static DialogueDefinition parse(ResourceLocation id, JsonObject root) {
        DialogueDefinition.Builder builder = DialogueDefinition.builder(id);
        if (hasNonNull(root, "title")) {
            builder.title(GsonHelper.getAsString(root, "title"));
        }

        JsonObject nodes = GsonHelper.getAsJsonObject(root, "nodes");
        String startId = GsonHelper.getAsString(root, "start");

        parseNode(builder, startId, nodes.getAsJsonObject(startId));
        for (Map.Entry<String, JsonElement> entry : nodes.entrySet()) {
            if (entry.getKey().equals(startId)) {
                continue;
            }
            parseNode(builder, entry.getKey(), entry.getValue().getAsJsonObject());
        }

        return builder.build();
    }

    private static void parseNode(DialogueDefinition.Builder builder, String nodeId, JsonObject nodeJson) {
        builder.node(nodeId);

        if (hasNonNull(nodeJson, "lines")) {
            for (JsonElement lineElement : nodeJson.getAsJsonArray("lines")) {
                JsonObject lineJson = lineElement.getAsJsonObject();
                builder.line(GsonHelper.getAsString(lineJson, "speaker", ""), GsonHelper.getAsString(lineJson, "text"));
            }
        }

        if (hasNonNull(nodeJson, "choices")) {
            for (JsonElement choiceElement : nodeJson.getAsJsonArray("choices")) {
                JsonObject choiceJson = choiceElement.getAsJsonObject();
                String choiceId = hasNonNull(choiceJson, "id") ? GsonHelper.getAsString(choiceJson, "id") : null;
                builder.choice(choiceId, GsonHelper.getAsString(choiceJson, "text"));
                if (hasNonNull(choiceJson, "target")) {
                    builder.gotoNode(GsonHelper.getAsString(choiceJson, "target"));
                }
            }
        } else if (hasNonNull(nodeJson, "jump")) {
            builder.jump(GsonHelper.getAsString(nodeJson, "jump"));
        } else {
            builder.end();
        }
    }
}

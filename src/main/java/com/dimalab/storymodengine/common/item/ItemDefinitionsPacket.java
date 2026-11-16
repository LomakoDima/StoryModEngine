package com.dimalab.storymodengine.common.item;

import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.context.PacketContext;
import com.dimalab.storymodengine.api.network.ClientboundPacket;
import com.dimalab.storymodengine.api.network.PacketHandler;
import com.dimalab.storymodengine.api.network.annotation.Packet;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Packet
public record ItemDefinitionsPacket(byte[] json) implements ClientboundPacket, PacketHandler {

    public static ItemDefinitionsPacket of(Collection<ItemDefinition> definitions) {
        JsonArray array = new JsonArray();
        for (ItemDefinition definition : definitions) {
            JsonObject entry = definition.toJson();
            entry.addProperty("id", definition.id().toString());
            array.add(entry);
        }
        return new ItemDefinitionsPacket(array.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void handle(PacketContext context) {
        List<ItemDefinition> definitions = new ArrayList<>();
        try {
            for (JsonElement element : JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject entry = element.getAsJsonObject();
                ResourceLocation id = ResourceLocation.tryParse(entry.get("id").getAsString());
                if (id != null) definitions.add(ItemDefinition.parse(id, entry));
            }
        } catch (Exception e) {
            EngineLog.channel("Items").warn("Item definitions from the server could not be read: {}", e.toString());
            return;
        }
        ItemDefinitions.replaceAll(definitions);
    }
}

package com.dimalab.storymodengine.common.cinematic.network;

import com.dimalab.storymodengine.common.cinematic.json.CutsceneJsonLoader;
import com.dimalab.storymodengine.common.cinematic.json.CutsceneSources;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.network.serialization.SerializerRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class CutsceneSync {

    private CutsceneSync() {
    }

    public static void sendAll(ServerPlayer player) {
        if (isHost(player)) {
            return;
        }
        for (Map.Entry<ResourceLocation, JsonObject> entry : CutsceneSources.all().entrySet()) {
            send(player, entry.getKey(), entry.getValue());
        }
    }

    public static void broadcastAll() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendAll(player);
        }
    }

    public static void broadcast(ResourceLocation id, JsonObject json) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (isHost(player)) {
                continue;
            }
            if (json == null) {
                Network.sendToPlayer(player, new SyncCutsceneDefinitionPacket(id, new byte[0], true));
            } else {
                send(player, id, json);
            }
        }
    }

    public static void receive(ResourceLocation id, byte[] data, boolean removed) {
        if (removed) {
            CutsceneRegistry.unregister(id);
            CutsceneSources.remove(id);
            return;
        }
        try {
            JsonObject json = JsonParser.parseString(unpack(data)).getAsJsonObject();
            CutsceneRegistry.register(CutsceneJsonLoader.parse(id, json));
            CutsceneSources.put(id, json);
        } catch (Exception e) {
            EngineLog.channel("Cinematic").warn("Cutscene {} arrived from the server but could not be parsed: {}", id, e.toString());
        }
    }

    private static void send(ServerPlayer player, ResourceLocation id, JsonObject json) {
        byte[] data;
        try {
            data = pack(json.toString());
        } catch (IOException e) {
            EngineLog.channel("Cinematic").warn("Cutscene {} could not be packed for sending: {}", id, e.toString());
            return;
        }
        if (data.length > SerializerRegistry.MAX_COLLECTION_SIZE) {
            EngineLog.channel("Cinematic").warn(
                    "Cutscene {} is too large to sync ({} bytes compressed, limit {}); the client will not receive it",
                    id, data.length, SerializerRegistry.MAX_COLLECTION_SIZE);
            return;
        }
        Network.sendToPlayer(player, new SyncCutsceneDefinitionPacket(id, data, false));
    }

    private static boolean isHost(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        return server != null && server.isSingleplayerOwner(player.getGameProfile());
    }

    private static byte[] pack(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    private static String unpack(byte[] data) throws IOException {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

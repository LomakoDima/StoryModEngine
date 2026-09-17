package com.dimalab.storymodengine.client.model;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerSkinSource {

    private static final Map<String, ResourceLocation> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();

    private static String lastLoggedNameOrUuid;
    private static ResourceLocation lastLoggedLocation;
    private static long lastLoggedAtMillis;
    private static final long DEBUG_RELOG_INTERVAL_MS = 3000;

    private PlayerSkinSource() {
    }

    public static ResourceLocation textureFor(String nameOrUuid) {
        UUID uuid = tryParseUuid(nameOrUuid);

        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            PlayerInfo info = uuid != null ? connection.getPlayerInfo(uuid) : connection.getPlayerInfo(nameOrUuid);
            if (info != null) {
                return logResolution(nameOrUuid, info.getSkinLocation(), "live-connection");
            }
        }

        ResourceLocation cached = CACHE.get(nameOrUuid);
        if (cached != null) {
            return logResolution(nameOrUuid, cached, "async-cache");
        }

        requestAsync(nameOrUuid, uuid);
        return logResolution(nameOrUuid, DefaultPlayerSkin.getDefaultSkin(uuid != null ? uuid : offlineUuid(nameOrUuid)), "default-fallback");
    }

    private static ResourceLocation logResolution(String nameOrUuid, ResourceLocation location, String path) {
        long now = System.currentTimeMillis();
        boolean unchanged = nameOrUuid.equals(lastLoggedNameOrUuid) && location.equals(lastLoggedLocation);
        if (unchanged && now - lastLoggedAtMillis < DEBUG_RELOG_INTERVAL_MS) {
            return location;
        }
        lastLoggedNameOrUuid = nameOrUuid;
        lastLoggedLocation = location;
        lastLoggedAtMillis = now;
        EngineLog.channel("Model").info("[skin-debug] textureFor('{}') -> path={} location={}", nameOrUuid, path, location);
        return location;
    }

    private static void requestAsync(String nameOrUuid, UUID uuid) {
        if (!PENDING.add(nameOrUuid)) {
            return;
        }
        GameProfile partial = uuid != null ? new GameProfile(uuid, "") : new GameProfile(Util.NIL_UUID, nameOrUuid);
        SkullBlockEntity.updateGameprofile(partial, profile ->
                Minecraft.getInstance().getSkinManager().registerSkins(profile, (type, location, texture) -> {
                    if (type == MinecraftProfileTexture.Type.SKIN) {
                        CACHE.put(nameOrUuid, location);
                    }
                }, false));
    }

    private static UUID tryParseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static UUID offlineUuid(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }
}

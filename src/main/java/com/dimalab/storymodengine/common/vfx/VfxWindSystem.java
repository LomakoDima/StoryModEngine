package com.dimalab.storymodengine.common.vfx;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.network.Network;
import com.dimalab.storymodengine.common.vfx.network.VfxWindPacket;
import com.dimalab.storymodengine.common.world.WorldSettingsData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class VfxWindSystem {

    private VfxWindSystem() {
    }

    public static void set(MinecraftServer server, float angle, float strength, float gust) {
        WorldSettingsData data = WorldSettingsData.get(server);
        if (data.setWind(angle, strength, gust)) {
            broadcast(server);
        }
    }

    private static VfxWindPacket packet(MinecraftServer server) {
        WorldSettingsData data = WorldSettingsData.get(server);
        return new VfxWindPacket(data.windAngle(), data.windStrength(), data.windGust());
    }

    public static void broadcast(MinecraftServer server) {
        VfxWindPacket packet = packet(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Network.sendToPlayer(player, packet);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getServer() != null) {
            Network.sendToPlayer(player, packet(player.getServer()));
        }
    }

    @StoryCommand("vfx_wind")
    public static void vfxWind(ServerPlayer player, double angle, double strength) {
        WorldSettingsData data = WorldSettingsData.get(player.getServer());
        set(player.getServer(), (float) angle, (float) strength, data.windGust());
    }

    @StoryCommand("vfx_wind_gust")
    public static void vfxWindGust(ServerPlayer player, double gust) {
        WorldSettingsData data = WorldSettingsData.get(player.getServer());
        set(player.getServer(), data.windAngle(), data.windStrength(), (float) gust);
    }

    @StoryCommand("vfx_wind_calm")
    public static void vfxWindCalm(ServerPlayer player) {
        WorldSettingsData data = WorldSettingsData.get(player.getServer());
        set(player.getServer(), data.windAngle(), 0f, data.windGust());
    }
}

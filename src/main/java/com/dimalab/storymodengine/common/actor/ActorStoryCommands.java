package com.dimalab.storymodengine.common.actor;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CinematicManager;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.entity.npc.NpcScriptCommands;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

public final class ActorStoryCommands {

    private ActorStoryCommands() {
    }

    public static Vec3 waypoint(String name) {
        ActorIndex.Entry entry = ActorIndex.find(name, ActorKind.WAYPOINT);
        return entry == null ? null : entry.position();
    }

    public static Vec3 waypointOrOrigin(String name) {
        Vec3 position = waypoint(name);
        return position == null ? Vec3.ZERO : position;
    }

    @StoryCommand("npc_move_to_waypoint")
    public static void npcMoveToWaypoint(ServerPlayer player, String npc, String waypoint) {
        Vec3 target = waypoint(waypoint);
        if (target == null) {
            EngineLog.channel("Actor").warn("npc_move_to_waypoint: no waypoint named '{}'", waypoint);
            return;
        }
        NpcScriptCommands.npcMoveTo(player, npc, target.x, target.y, target.z);
    }

    @StoryCommand("teleport_to_waypoint")
    public static void teleportToWaypoint(ServerPlayer player, String waypoint) {
        ActorIndex.Entry entry = ActorIndex.find(waypoint, ActorKind.WAYPOINT);
        if (entry == null) {
            EngineLog.channel("Actor").warn("teleport_to_waypoint: no waypoint named '{}'", waypoint);
            return;
        }
        Vec3 target = entry.position();
        player.teleportTo(player.serverLevel(), target.x, target.y, target.z, entry.yaw(), player.getXRot());
    }

    @StoryCommand("camera_view")
    public static void cameraView(ServerPlayer player, String camera, double seconds) {
        ActorIndex.Entry entry = ActorIndex.find(camera, ActorKind.CAMERA);
        if (entry == null) {
            EngineLog.channel("Actor").warn("camera_view: no camera named '{}'", camera);
            return;
        }
        int ticks = Math.max(1, (int) Math.round(seconds * 20.0));
        Vec3 position = entry.position();
        float fov = (float) entry.props().getDouble("fov");
        ResourceLocation id = new ResourceLocation(StoryModEngine.MODID, "camera_view/" + camera.toLowerCase().replaceAll("[^a-z0-9_./-]", "_"));
        CutsceneDefinition definition = CutsceneDefinition.define(id)
                .duration(ticks)
                .shot(0, ticks, track -> track
                        .position(0, CutsceneDefinition.pos(position.x, position.y, position.z))
                        .rotation(0, CutsceneDefinition.rot(entry.yaw(), entry.pitch()))
                        .fov(0, fov))
                .build();
        CutsceneRegistry.register(definition);
        CinematicManager.play(player, definition, Map.of());
    }
}

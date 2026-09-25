package com.dimalab.storymodengine.common.vfx;

import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.actor.ActorIndex;
import com.dimalab.storymodengine.common.actor.ActorKind;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.entity.EntityTargeting;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public final class VfxStoryCommands {

    private static final Map<String, ServerEffectHandle> NAMED = new HashMap<>();

    private VfxStoryCommands() {
    }

    public static ServerEffectHandle named(String name) {
        return NAMED.get(name);
    }

    private static ResourceLocation id(String effect) {
        ResourceLocation id = ResourceLocation.tryParse(effect);
        if (id == null) {
            EngineLog.channel("Vfx").warn("'{}' is not a valid VFX id", effect);
        }
        return id;
    }

    private static void remember(String name, ServerEffectHandle handle) {
        ServerEffectHandle previous = NAMED.put(name, handle);
        if (previous != null) {
            previous.stop();
        }
    }

    @StoryCommand("vfx_play")
    public static void vfxPlay(ServerPlayer player, String name, String effect, double x, double y, double z) {
        ResourceLocation id = id(effect);
        if (id != null) {
            remember(name, ServerVfx.play(player.serverLevel(), id, new Vec3(x, y, z)));
        }
    }

    @StoryCommand("vfx_play_here")
    public static void vfxPlayHere(ServerPlayer player, String name, String effect) {
        ResourceLocation id = id(effect);
        if (id != null) {
            remember(name, ServerVfx.play(player.serverLevel(), id, player.position()));
        }
    }

    @StoryCommand("vfx_play_on")
    public static void vfxPlayOn(ServerPlayer player, String name, String effect, String target) {
        ResourceLocation id = id(effect);
        if (id == null) {
            return;
        }
        Entity entity = EntityTargeting.resolve(player.serverLevel(), target);
        if (entity == null) {
            EngineLog.channel("Vfx").warn("vfx_play_on: no entity '{}' to attach '{}' to", target, effect);
            return;
        }
        remember(name, ServerVfx.playOn(entity, id, Vec3.ZERO, true, Map.of()));
    }

    @StoryCommand("vfx_play_on_bone")
    public static void vfxPlayOnBone(ServerPlayer player, String name, String effect, String target, String bone) {
        ResourceLocation id = id(effect);
        if (id == null) {
            return;
        }
        Entity entity = EntityTargeting.resolve(player.serverLevel(), target);
        if (entity == null) {
            EngineLog.channel("Vfx").warn("vfx_play_on_bone: no entity '{}' to attach '{}' to", target, effect);
            return;
        }
        remember(name, ServerVfx.playOn(entity, id, Vec3.ZERO, true, Map.of(), bone));
    }

    @StoryCommand("vfx_beam")
    public static void vfxBeam(ServerPlayer player, String name, String effect, String from, String to) {
        vfxBeamBones(player, name, effect, from, "", to, "");
    }

    @StoryCommand("vfx_beam_bones")
    public static void vfxBeamBones(ServerPlayer player, String name, String effect, String from, String fromBone, String to, String toBone) {
        ResourceLocation id = id(effect);
        if (id == null) {
            return;
        }
        Entity source = resolve(player, from);
        Entity target = resolve(player, to);
        if (source == null || target == null) {
            EngineLog.channel("Vfx").warn("vfx_beam: cannot resolve '{}' → '{}'", from, to);
            return;
        }
        remember(name, ServerVfx.playBeam(source, fromBone, target, toBone, id, Map.of()));
    }

    @StoryCommand("vfx_beam_to")
    public static void vfxBeamTo(ServerPlayer player, String name, String effect, String from, double x, double y, double z) {
        ResourceLocation id = id(effect);
        if (id == null) {
            return;
        }
        Entity source = resolve(player, from);
        if (source == null) {
            EngineLog.channel("Vfx").warn("vfx_beam_to: no entity '{}'", from);
            return;
        }
        remember(name, ServerVfx.playBeam(source, "", new Vec3(x, y, z), id, Map.of()));
    }

    private static Entity resolve(ServerPlayer player, String target) {
        if (target.equals("@s") || target.equalsIgnoreCase("player")) {
            return player;
        }
        return EntityTargeting.resolve(player.serverLevel(), target);
    }

    @StoryCommand("vfx_param")
    public static void vfxParam(ServerPlayer player, String name, String param, double value) {
        ServerEffectHandle handle = NAMED.get(name);
        if (handle != null) {
            handle.setParam(param, value);
            return;
        }
        SmeActorEntity actor = actor(player.getServer(), name);
        if (actor == null) {
            EngineLog.channel("Vfx").warn("vfx_param: no effect or VFX actor named '{}'", name);
            return;
        }
        setActorParam(actor, param, value);
    }

    @StoryCommand("vfx_color")
    public static void vfxColor(ServerPlayer player, String name, String param, String color) {
        double value;
        try {
            value = VfxParams.color(color);
        } catch (IllegalArgumentException e) {
            EngineLog.channel("Vfx").warn("vfx_color: {}", e.getMessage());
            return;
        }
        ServerEffectHandle handle = NAMED.get(name);
        if (handle != null) {
            handle.setParam(param, value);
            return;
        }
        SmeActorEntity actor = actor(player.getServer(), name);
        if (actor == null) {
            EngineLog.channel("Vfx").warn("vfx_color: no effect or VFX actor named '{}'", name);
            return;
        }
        setActorParam(actor, param, value);
    }

    @StoryCommand("vfx_stop")
    public static void vfxStop(ServerPlayer player, String name) {
        ServerEffectHandle handle = NAMED.remove(name);
        if (handle != null) {
            handle.stop();
            return;
        }
        SmeActorEntity actor = actor(player.getServer(), name);
        if (actor != null) {
            setActorEnabled(actor, false);
        }
    }

    @StoryCommand("vfx_start")
    public static void vfxStart(ServerPlayer player, String name) {
        SmeActorEntity actor = actor(player.getServer(), name);
        if (actor == null) {
            EngineLog.channel("Vfx").warn("vfx_start: no VFX actor named '{}'", name);
            return;
        }
        setActorEnabled(actor, true);
    }

    @StoryCommand("vfx_enable")
    public static void vfxEnable(ServerPlayer player, String name, boolean enabled) {
        SmeActorEntity actor = actor(player.getServer(), name);
        if (actor == null) {
            EngineLog.channel("Vfx").warn("vfx_enable: no VFX actor named '{}'", name);
            return;
        }
        setActorEnabled(actor, enabled);
    }

    @StoryCommand("vfx_trigger")
    public static void vfxTrigger(ServerPlayer player, String name) {
        SmeActorEntity actor = actor(player.getServer(), name);
        if (actor == null) {
            EngineLog.channel("Vfx").warn("vfx_trigger: no VFX actor named '{}'", name);
            return;
        }
        if (!actor.propBool("enabled")) {
            setActorEnabled(actor, true);
        }
        actor.pulse();
    }

    public static SmeActorEntity actor(MinecraftServer server, String name) {
        if (server == null) {
            return null;
        }
        ActorIndex.Entry entry = ActorIndex.find(name, ActorKind.VFX);
        if (entry == null) {
            return null;
        }
        ResourceLocation dimension = ResourceLocation.tryParse(entry.dimension());
        ServerLevel level = dimension == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        Entity entity = level == null ? null : level.getEntity(entry.uuid());
        return entity instanceof SmeActorEntity actor && actor.kind() == ActorKind.VFX ? actor : null;
    }

    private static void setActorParam(SmeActorEntity actor, String param, double value) {
        CompoundTag props = actor.props();
        CompoundTag params = props.getCompound("params");
        params.putDouble(param, value);
        props.put("params", params);
        actor.setProps(props);
    }

    private static void setActorEnabled(SmeActorEntity actor, boolean enabled) {
        CompoundTag props = actor.props();
        props.putBoolean("enabled", enabled);
        actor.setProps(props);
    }
}

package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.cinematic.SkipPolicy;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.cinematic.network.CutsceneControlAction;
import com.dimalab.storymodengine.common.cinematic.network.PlayCutscenePacket;
import com.dimalab.storymodengine.common.cinematic.network.PlayTitleCardPacket;
import com.dimalab.storymodengine.common.cinematic.network.StopCutscenePacket;
import com.dimalab.storymodengine.common.cinematic.network.StopTitleCardPacket;
import com.dimalab.storymodengine.common.cinematic.network.SyncCutscenePlaybackPacket;
import com.dimalab.storymodengine.common.cinematic.persistence.CutscenePlaybackData;
import com.dimalab.storymodengine.common.cinematic.persistence.ModCinematicCapabilities;
import com.dimalab.storymodengine.common.cinematic.persistence.PersistedCutscene;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.cinematic.state.ActorState;
import com.dimalab.storymodengine.common.cinematic.titlecard.TitleCard;
import com.dimalab.storymodengine.common.cinematic.track.ActionTrack;
import com.dimalab.storymodengine.common.cinematic.track.ActorTrack;
import com.dimalab.storymodengine.common.cinematic.track.EventTrack;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowManager;
import com.dimalab.storymodengine.common.flow.registry.FlowRegistry;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.common.network.Network;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CinematicManager {

    private static final Map<UUID, ActiveCutscene> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveTitleCard> ACTIVE_TITLE_CARDS = new ConcurrentHashMap<>();

    private CinematicManager() {
    }

    public static void play(ServerPlayer player, CutsceneDefinition definition, Map<String, Integer> actorEntityIds) {
        play(player, definition, actorEntityIds, CutsceneAnchor.RECORDED);
    }

    public static void play(ServerPlayer player, CutsceneDefinition definition, Map<String, Integer> actorEntityIds,
                            CutsceneAnchor anchor) {
        CutsceneAnchor placed = anchor == null ? CutsceneAnchor.RECORDED : anchor;
        if (ACTIVE.containsKey(player.getUUID())) {
            stop(player);
        }
        ACTIVE.put(player.getUUID(), new ActiveCutscene(player, definition, actorEntityIds, placed));
        Network.sendToPlayer(player, new PlayCutscenePacket(definition.id(), actorEntityIds, 0, placed));
        Events.post(new CutsceneStartedEvent(player, definition.id()));
        persist(player, definition.id(), 0, actorEntityIds, placed);
        EngineLog.channel("Cinematic").info("Cutscene '{}' started for {}", definition.id(), player.getGameProfile().getName());
    }

    public static void stop(ServerPlayer player) {
        ActiveCutscene active = ACTIVE.remove(player.getUUID());
        if (active == null) {
            return;
        }
        Network.sendToPlayer(player, new StopCutscenePacket(active.definition.id()));
        Events.post(new CutsceneCancelledEvent(player, active.definition.id()));
        clearPersisted(player);
        EngineLog.channel("Cinematic").info("Cutscene '{}' cancelled for {}", active.definition.id(), player.getGameProfile().getName());
    }

    public static int hotSwap(ResourceLocation id) {
        CutsceneDefinition definition = CutsceneRegistry.get(id);
        int swapped = 0;
        for (ActiveCutscene active : ACTIVE.values().toArray(new ActiveCutscene[0])) {
            if (!active.definition.id().equals(id)) {
                continue;
            }
            if (definition == null) {
                stop(active.player);
                swapped++;
                continue;
            }
            int lastTick = Math.max(0, definition.timeline().durationTicks() - 1);
            int tick = Math.min(active.elapsedTicks, lastTick);
            ActiveCutscene next = new ActiveCutscene(active.player, definition, active.actorEntityIds, active.anchor);
            next.elapsedTicks = tick;
            next.cinematicTime = tick;
            next.lastFiredTick = tick;
            next.paused = active.paused;
            next.speed = active.speed;
            ACTIVE.put(active.player.getUUID(), next);
            Network.sendToPlayer(active.player, new PlayCutscenePacket(id, active.actorEntityIds, tick, active.anchor));
            if (next.paused || next.speed != 1f) {
                Network.sendToPlayer(active.player, new SyncCutscenePlaybackPacket(id, tick, next.speed, next.paused));
            }
            swapped++;
        }
        if (swapped > 0) {
            EngineLog.channel("Cinematic").info("Cutscene '{}' hot-swapped for {} players without stopping", id, swapped);
        }
        return swapped;
    }

    public static void playSequence(ServerPlayer player, List<CutsceneDefinition> definitions) {
        if (definitions.isEmpty()) {
            return;
        }
        List<Flow> steps = new ArrayList<>();
        for (CutsceneDefinition definition : definitions) {
            steps.add(Flow.action(ctx -> play(ctx.player(), definition, Map.of())));
            steps.add(Flow.waitForEvent(CutsceneCompletedEvent.class,
                    (ctx, event) -> event.cutsceneId().equals(definition.id()) && event.player().equals(ctx.player())));
        }
        Flow flow = Flow.sequence(steps.toArray(new Flow[0]));
        ResourceLocation flowId = new ResourceLocation(StoryModEngine.MODID, "cinematic_sequence_" + UUID.randomUUID());
        FlowRegistry.register(flowId, flow);
        FlowManager.start(flowId, player);
    }

    public static void resumeAll(ServerPlayer player) {
        CutscenePlaybackData data = Capabilities.get(player, ModCinematicCapabilities.PLAYBACK_DATA);
        PersistedCutscene persisted = data == null ? null : data.activeCutscene.orElse(null);
        if (persisted == null) {
            return;
        }
        CutsceneDefinition definition = CutsceneRegistry.get(persisted.definitionId());
        if (definition == null) {
            EngineLog.channel("Cinematic").warn(
                    "resumeAll: '{}' has no cutscene registered under '{}', dropping the saved playback state",
                    player.getGameProfile().getName(), persisted.definitionId());
            data.activeCutscene = Optional.empty();
            return;
        }
        CutsceneAnchor anchor = persisted.anchor() == null ? CutsceneAnchor.RECORDED : persisted.anchor();
        ActiveCutscene active = new ActiveCutscene(player, definition, persisted.actorEntityIds(), anchor);
        active.elapsedTicks = persisted.tick();
        active.cinematicTime = persisted.tick();
        active.lastFiredTick = persisted.tick();
        ACTIVE.put(player.getUUID(), active);
        Network.sendToPlayer(player, new PlayCutscenePacket(definition.id(), persisted.actorEntityIds(), persisted.tick(), anchor));
        EngineLog.channel("Cinematic").info(
                "Resumed cutscene '{}' for {} at tick {}", definition.id(), player.getGameProfile().getName(), persisted.tick());
    }

    private static void persist(ServerPlayer player, ResourceLocation definitionId, int tick, Map<String, Integer> actorEntityIds,
                                CutsceneAnchor anchor) {
        CutscenePlaybackData data = Capabilities.get(player, ModCinematicCapabilities.PLAYBACK_DATA);
        if (data == null) {
            return;
        }
        data.activeCutscene = Optional.of(new PersistedCutscene(definitionId, tick, actorEntityIds, anchor));
        Capabilities.markDirty(player, ModCinematicCapabilities.PLAYBACK_DATA);
    }

    private static void clearPersisted(ServerPlayer player) {
        CutscenePlaybackData data = Capabilities.get(player, ModCinematicCapabilities.PLAYBACK_DATA);
        if (data == null) {
            return;
        }
        data.activeCutscene = Optional.empty();
        Capabilities.markDirty(player, ModCinematicCapabilities.PLAYBACK_DATA);
    }

    public static boolean isPlaying(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    public static ResourceLocation find(ServerPlayer player) {
        ActiveCutscene active = ACTIVE.get(player.getUUID());
        return active == null ? null : active.definition.id();
    }

    public static void playTitleCard(ServerPlayer player, TitleCard titleCard) {
        if (ACTIVE_TITLE_CARDS.containsKey(player.getUUID())) {
            cancelTitleCard(player);
        }
        ACTIVE_TITLE_CARDS.put(player.getUUID(), new ActiveTitleCard(player, titleCard));
        Network.sendToPlayer(player, new PlayTitleCardPacket(titleCard));
        Events.post(new TitleCardStartedEvent(player));
        EngineLog.channel("Cinematic").info("TitleCard '{}' started for {}", titleCard.title().getString(), player.getGameProfile().getName());
    }

    public static void cancelTitleCard(ServerPlayer player) {
        ActiveTitleCard active = ACTIVE_TITLE_CARDS.remove(player.getUUID());
        if (active == null) {
            return;
        }
        Network.sendToPlayer(player, new StopTitleCardPacket());
        Events.post(new TitleCardCancelledEvent(player));
        EngineLog.channel("Cinematic").info("TitleCard cancelled for {}", player.getGameProfile().getName());
    }

    public static boolean isPlayingTitleCard(ServerPlayer player) {
        return ACTIVE_TITLE_CARDS.containsKey(player.getUUID());
    }

    public static void tick() {
        if (!ACTIVE.isEmpty()) {
            for (ActiveCutscene active : ACTIVE.values().toArray(new ActiveCutscene[0])) {
                try {
                    tickOne(active);
                } catch (Exception e) {
                    EngineLog.channel("Cinematic").error(
                            "Cutscene '" + active.definition.id() + "' for " + active.player.getGameProfile().getName()
                                    + " threw during tick(); dropping it so other players' cutscenes keep running", e);
                    ACTIVE.remove(active.player.getUUID());
                }
            }
        }
        if (!ACTIVE_TITLE_CARDS.isEmpty()) {
            for (ActiveTitleCard active : ACTIVE_TITLE_CARDS.values().toArray(new ActiveTitleCard[0])) {
                try {
                    tickOneTitleCard(active);
                } catch (Exception e) {
                    EngineLog.channel("Cinematic").error(
                            "TitleCard for " + active.player.getGameProfile().getName()
                                    + " threw during tick(); dropping it so other players' title cards keep running", e);
                    ACTIVE_TITLE_CARDS.remove(active.player.getUUID());
                }
            }
        }
    }

    private static void applyAuthoritativeActors(ActiveCutscene active, Timeline timeline) {
        if (timeline.actorTracks().isEmpty()) {
            return;
        }
        CutsceneContext context = new CutsceneContext(active.player.serverLevel(), active.player, active.actorEntityIds);
        for (ActorTrack track : timeline.actorTracks()) {
            if (!track.authoritative()) {
                continue;
            }
            Entity entity = track.binding().resolve(context.level(), context);
            if (entity == null) {
                continue;
            }
            ActorState state = track.evaluate(active.elapsedTicks, 0f);
            state.position().ifPresent(pos -> entity.moveTo(pos.x, pos.y, pos.z));
            state.rotation().ifPresent(rot -> {
                float[] yawPitch = Angles.toYawPitch(rot);
                entity.setYRot(yawPitch[0]);
                entity.setXRot(yawPitch[1]);
                entity.setYHeadRot(yawPitch[0]);
            });
            state.visible().ifPresent(visible -> entity.setInvisible(!visible));
        }
    }

    private static void tickOneTitleCard(ActiveTitleCard active) {
        active.elapsedTicks++;
        if (active.elapsedTicks >= active.titleCard.totalTicks()) {
            ACTIVE_TITLE_CARDS.remove(active.player.getUUID());
            Events.post(new TitleCardCompletedEvent(active.player));
            EngineLog.channel("Cinematic").info("TitleCard completed for {}", active.player.getGameProfile().getName());
        }
    }

    public static void handleControlRequest(ServerPlayer player, ResourceLocation cutsceneId, CutsceneControlAction action, int tickArg, float speedArg) {
        ActiveCutscene active = ACTIVE.get(player.getUUID());
        if (active == null || !active.definition.id().equals(cutsceneId)) {
            EngineLog.channel("Cinematic").warn(
                    "handleControlRequest({}): '{}' has no such cutscene active, ignoring", action, player.getGameProfile().getName());
            return;
        }
        Timeline timeline = active.definition.timeline();
        int lastTick = Math.max(0, timeline.durationTicks() - 1);

        switch (action) {
            case PAUSE -> active.paused = true;
            case RESUME -> active.paused = false;
            case SPEED -> active.speed = Mth.clamp(speedArg, 0.01f, 8f);
            case SEEK -> {
                int target = Mth.clamp(tickArg, 0, lastTick);
                if (target > active.elapsedTicks && timeline.skipPolicy() == SkipPolicy.NON_SKIPPABLE) {
                    EngineLog.channel("Cinematic").warn(
                            "handleControlRequest(SEEK): '{}' is NON_SKIPPABLE, refusing a forward seek from {}", cutsceneId, player.getGameProfile().getName());
                } else {
                    seekActive(active, target);
                }
            }
            case SKIP -> {
                if (timeline.skipPolicy() == SkipPolicy.NON_SKIPPABLE) {
                    EngineLog.channel("Cinematic").warn(
                            "handleControlRequest(SKIP): '{}' is NON_SKIPPABLE, refusing skip from {}", cutsceneId, player.getGameProfile().getName());
                } else if (timeline.skipPolicy() == SkipPolicy.SKIP_TO_MARKER && timeline.defaultSkipMarker() != null
                        && timeline.markerTick(timeline.defaultSkipMarker()) != null) {
                    seekActive(active, timeline.markerTick(timeline.defaultSkipMarker()));
                } else {
                    seekActive(active, lastTick);
                }
            }
        }

        Network.sendToPlayer(player, new SyncCutscenePlaybackPacket(cutsceneId, active.elapsedTicks, active.speed, active.paused));
    }

    private static void seekActive(ActiveCutscene active, int tick) {
        active.elapsedTicks = tick;
        active.cinematicTime = tick;
        active.lastFiredTick = tick;
    }

    private static void tickOne(ActiveCutscene active) {
        if (active.paused) {
            return;
        }
        Timeline timeline = active.definition.timeline();
        int duration = timeline.durationTicks();
        active.cinematicTime += active.speed;
        int previousTick = active.elapsedTicks;
        active.elapsedTicks = Math.min((int) active.cinematicTime, duration);

        applyAuthoritativeActors(active, timeline);

        for (int t = active.lastFiredTick + 1; t <= active.elapsedTicks; t++) {
            for (Trigger trigger : timeline.triggers()) {
                if (trigger.tick() == t) {
                    Events.post(new CutsceneTriggerEvent(active.player, active.definition.id(), trigger.id()));
                    EngineLog.channel("Cinematic").debug("Trigger '{}' fired for '{}'", trigger.id(), active.definition.id());
                }
            }
            for (EventTrack.EventCue cue : timeline.events().cues()) {
                if (cue.tick() == t) {
                    try {
                        Events.post(cue.event().get());
                    } catch (Exception e) {
                        EngineLog.channel("Cinematic").error(
                                "EventTrack cue at tick " + cue.tick() + " on '" + active.definition.id() + "' threw", e);
                    }
                }
            }
            for (ActionTrack.ActionCue cue : timeline.actions().cues()) {
                if (cue.tick() == t) {
                    try {
                        cue.action().accept(active.player);
                    } catch (Exception e) {
                        EngineLog.channel("Cinematic").error(
                                "ActionTrack cue at tick " + cue.tick() + " on '" + active.definition.id() + "' threw", e);
                    }
                }
            }
        }
        active.lastFiredTick = active.elapsedTicks;

        if (active.elapsedTicks >= duration) {
            ACTIVE.remove(active.player.getUUID());
            Events.post(new CutsceneCompletedEvent(active.player, active.definition.id()));
            clearPersisted(active.player);
            EngineLog.channel("Cinematic").info(
                    "Cutscene '{}' completed for {}", active.definition.id(), active.player.getGameProfile().getName());
        } else if (active.elapsedTicks / PERSIST_INTERVAL_TICKS != previousTick / PERSIST_INTERVAL_TICKS) {
            persist(active.player, active.definition.id(), active.elapsedTicks, active.actorEntityIds, active.anchor);
        }
    }

    private static final int PERSIST_INTERVAL_TICKS = 20;

    private static final class ActiveCutscene {
        final ServerPlayer player;
        final CutsceneDefinition definition;
        final Map<String, Integer> actorEntityIds;
        final CutsceneAnchor anchor;
        int elapsedTicks;
        float cinematicTime;
        int lastFiredTick;
        boolean paused;
        float speed = 1f;

        ActiveCutscene(ServerPlayer player, CutsceneDefinition definition, Map<String, Integer> actorEntityIds,
                       CutsceneAnchor anchor) {
            this.player = player;
            this.definition = definition;
            this.actorEntityIds = actorEntityIds;
            this.anchor = anchor;
        }
    }

    private static final class ActiveTitleCard {
        final ServerPlayer player;
        final TitleCard titleCard;
        int elapsedTicks;

        ActiveTitleCard(ServerPlayer player, TitleCard titleCard) {
            this.player = player;
            this.titleCard = titleCard;
        }
    }
}

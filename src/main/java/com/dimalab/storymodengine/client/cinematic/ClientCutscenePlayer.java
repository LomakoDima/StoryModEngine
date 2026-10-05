package com.dimalab.storymodengine.client.cinematic;

import com.dimalab.storymodengine.client.ui.hud.builtin.ClientCinematicHud;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.cinematic.CutsceneContext;
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition;
import com.dimalab.storymodengine.common.cinematic.CutsceneRuntime;
import com.dimalab.storymodengine.api.cinematic.PlaybackState;
import com.dimalab.storymodengine.common.cinematic.Shot;
import com.dimalab.storymodengine.common.cinematic.Timeline;
import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.registry.CutsceneRegistry;
import com.dimalab.storymodengine.common.cinematic.state.ActorState;
import com.dimalab.storymodengine.common.cinematic.state.AudioCue;
import com.dimalab.storymodengine.common.cinematic.state.CameraState;
import com.dimalab.storymodengine.common.cinematic.state.FadeState;
import com.dimalab.storymodengine.common.cinematic.state.Subtitle;
import com.dimalab.storymodengine.common.cinematic.track.ActorTrack;
import com.dimalab.storymodengine.common.cinematic.track.VfxTrack;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.api.math.interp.Interpolators;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.Optional;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID, value = Dist.CLIENT)
public final class ClientCutscenePlayer {

    private static final CameraRig CAMERA = new CameraRig();
    private static CutsceneRuntime runtime;
    private static Subtitle lastSubtitle;
    private static float lastFov = 70f;
    private static float lastRoll = 0f;
    private static Shot currentShot;
    private static Shot enteringFromShot;
    private static int lastAppliedAudioTick = -1;
    private static int lastAppliedVfxTick = -1;
    private static boolean editorView;

    private ClientCutscenePlayer() {
    }

    public static void play(ResourceLocation cutsceneId, Map<String, Integer> actorEntityIds, int startTick) {
        play(cutsceneId, actorEntityIds, startTick, com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor.RECORDED);
    }

    public static void play(ResourceLocation cutsceneId, Map<String, Integer> actorEntityIds, int startTick,
                            com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor anchor) {
        CutsceneDefinition definition = CutsceneRegistry.get(cutsceneId);
        if (definition == null) {
            EngineLog.channel("Cinematic").warn("Received PlayCutscenePacket for unknown '{}', ignoring", cutsceneId);
            return;
        }
        playDefinition(definition, actorEntityIds, startTick, anchor);
    }

    public static void playDefinition(CutsceneDefinition definition, int startTick) {
        playDefinition(definition, Map.of(), startTick, com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor.RECORDED);
    }

    public static void stopAny() {
        if (runtime != null) {
            stopInternal();
        }
    }

    public static float renderTime() {
        if (runtime == null) {
            return -1f;
        }
        return (Math.max(0, runtime.instance().currentTick() - 1) + Minecraft.getInstance().getFrameTime()) / 20f;
    }

    public static int currentTick() {
        return runtime == null ? -1 : runtime.instance().currentTick();
    }

    private static void playDefinition(CutsceneDefinition definition, Map<String, Integer> actorEntityIds, int startTick,
                                       com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor anchor) {
        ResourceLocation cutsceneId = definition.id();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            EngineLog.channel("Cinematic").warn("Cannot play '{}' — no local player/level yet", cutsceneId);
            return;
        }
        editorViewEnd();
        if (runtime != null && runtime.isPlaying()) {
            stopInternal();
        }

        CutsceneContext context = new CutsceneContext(minecraft.level, minecraft.player, actorEntityIds,
                definition.origin(), anchor);
        runtime = new CutsceneRuntime(definition, context);
        CAMERA.start(minecraft.level);
        currentShot = null;
        enteringFromShot = null;
        lastAppliedAudioTick = -1;
        lastAppliedVfxTick = -1;
        VfxCueApplier.clear(true);
        runtime.play();
        if (startTick > 0) {
            runtime.seek(startTick);
            lastAppliedAudioTick = runtime.instance().currentTick();
            lastAppliedVfxTick = lastAppliedAudioTick;
        }
    }

    public static void stop(ResourceLocation cutsceneId) {
        if (runtime != null && runtime.instance().definition().id().equals(cutsceneId)) {
            stopInternal();
        }
    }

    private static void stopInternal() {
        runtime.stop();
        CAMERA.stop();
        ClientCinematicHud.clearSubtitle();
        ClientCinematicHud.clearFade();
        VfxCueApplier.clear(false);
        CutsceneClipApplier.restore();
        com.dimalab.storymodengine.client.postfx.LensFocus.INSTANCE.release(LENS_OWNER);
        lastSubtitle = null;
        currentShot = null;
        enteringFromShot = null;
        runtime = null;
    }

    public static boolean isActive() {
        return runtime != null;
    }

    public static void editorView(CameraState state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (state == null || minecraft.level == null) {
            editorViewEnd();
            return;
        }
        if (!editorView) {
            if (runtime != null) {
                stopInternal();
            }
            CAMERA.start(minecraft.level);
            editorView = true;
        }
        CAMERA.snap(state);
        lastFov = CAMERA.renderFrame(0f);
        lastRoll = CAMERA.roll(0f);
    }

    public static void editorViewEnd() {
        if (!editorView) {
            return;
        }
        editorView = false;
        CAMERA.stop();
    }

    public static boolean editorViewActive() {
        return editorView;
    }

    public static ResourceLocation activeCutsceneId() {
        return runtime == null ? null : runtime.instance().definition().id();
    }

    public static void pause() {
        if (runtime != null) {
            runtime.pause();
        }
    }

    public static void resume() {
        if (runtime != null) {
            runtime.resume();
        }
    }

    public static void setSpeed(float speed) {
        if (runtime != null) {
            runtime.setSpeed(speed);
        }
    }

    public static void seek(int tick) {
        if (runtime == null) {
            return;
        }
        runtime.seek(tick);
        CutsceneClipApplier.clearPostFx();
        lastAppliedAudioTick = runtime.instance().currentTick();
        lastAppliedVfxTick = lastAppliedAudioTick;
    }

    public static void jumpTo(String markerName) {
        if (runtime == null) {
            return;
        }
        runtime.jumpTo(markerName);
        lastAppliedAudioTick = runtime.instance().currentTick();
        lastAppliedVfxTick = lastAppliedAudioTick;
    }

    public static void skip() {
        if (runtime == null) {
            return;
        }
        runtime.skip();
        lastAppliedAudioTick = runtime.instance().currentTick();
        lastAppliedVfxTick = lastAppliedAudioTick;
    }

    public static void applySync(ResourceLocation cutsceneId, int tick, float speed, boolean paused) {
        if (runtime == null || !runtime.instance().definition().id().equals(cutsceneId)) {
            return;
        }
        seek(tick);
        runtime.setSpeed(speed);
        if (paused) {
            runtime.pause();
        } else {
            runtime.resume();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || runtime == null || !runtime.isPlaying()) {
            return;
        }
        try {
            tickOnce();
        } catch (Exception e) {
            EngineLog.channel("Cinematic").error("Cutscene playback threw during client tick — stopping it", e);
            stopInternal();
        }
    }

    private static void tickOnce() {
        int tick = runtime.instance().currentTick();
        CutsceneContext context = runtime.instance().context();
        Timeline timeline = runtime.instance().definition().timeline();
        context.refreshFrame();
        CutsceneClipApplier.apply(timeline, tick, 0f, false);
        com.dimalab.storymodengine.client.replay.CutsceneTakes.apply(timeline.takes(), tick, true, context.frame());
        com.dimalab.storymodengine.client.replay.CutsceneCast.apply(timeline.cast(), tick, true, context.frame());

        boolean transitionFadeActive = applyCamera(timeline, context, tick);

        for (ActorTrack track : timeline.actorTracks()) {
            if (track.authoritative()) {
                continue;
            }
            Entity entity = track.binding().resolve(context.level(), context);
            ActorState state = track.evaluate(tick, 0f);
            ActorApplier.apply(entity, state);
        }

        Subtitle subtitle = timeline.subtitles().evaluate(tick, 0f).orElse(null);
        if (subtitle != null) {
            ClientCinematicHud.showSubtitle(subtitle, subtitle.opacityAt(tick));
        } else if (lastSubtitle != null) {
            ClientCinematicHud.clearSubtitle();
        }
        lastSubtitle = subtitle;

        Optional<FadeState> authoredFade = timeline.fades().evaluate(tick, 0f);
        if (authoredFade.isPresent()) {
            ClientCinematicHud.showFade(authoredFade.get());
        } else if (!transitionFadeActive) {
            ClientCinematicHud.clearFade();
        }

        for (int t = lastAppliedAudioTick + 1; t <= tick; t++) {
            timeline.audio().evaluate(t, 0f).ifPresent(cue -> AudioApplier.play(cue, context.frame()));
        }
        lastAppliedAudioTick = tick;
        if (!timeline.vfx().isEmpty()) {
            for (int t = lastAppliedVfxTick + 1; t <= tick; t++) {
                for (VfxTrack.Cue cue : timeline.vfx().at(t)) {
                    VfxCueApplier.apply(cue, context);
                }
            }
        }
        lastAppliedVfxTick = tick;

        runtime.tickOnce();

        PlaybackState state = runtime.state();
        if (state == PlaybackState.COMPLETED || state == PlaybackState.CANCELLED) {
            stopInternal();
        }
    }

    private static boolean applyCamera(Timeline timeline, CutsceneContext context, int tick) {
        Shot shot = timeline.activeShot(tick);
        if (shot != currentShot) {
            enteringFromShot = currentShot;
            currentShot = shot;
        }
        if (shot == null) {
            return false;
        }

        CameraState state = context.frame().apply(shot.camera().evaluate(tick, 0f));
        int sinceStart = tick - shot.startTick();
        boolean inTransition = enteringFromShot != null && shot.transitionTicks() > 0 && sinceStart < shot.transitionTicks();

        if (inTransition && shot.transition() == Shot.Transition.CROSSFADE) {
            CameraState fromState = context.frame().apply(enteringFromShot.camera().evaluate(tick, 0f));
            float t = Mth.clamp((sinceStart + 1f) / shot.transitionTicks(), 0f, 1f);
            state = blend(fromState, state, t);
        }

        Quaternionf lookAtRotation = resolveLookAt(shot, context, state.position());
        if (lookAtRotation != null) {
            state = new CameraState(state.position(), lookAtRotation, state.fov(), state.roll());
        }

        CAMERA.tick(state);

        boolean transitionFadeActive = false;
        if (inTransition && shot.transition() == Shot.Transition.FADE) {
            float half = shot.transitionTicks() / 2f;
            float opacity = Mth.clamp(1f - Math.abs((sinceStart + 1f) - half) / half, 0f, 1f);
            ClientCinematicHud.showFade(new FadeState(0x000000, opacity));
            transitionFadeActive = true;
        }
        return transitionFadeActive;
    }

    private static Quaternionf resolveLookAt(Shot shot, CutsceneContext context, Vector3f cameraPosition) {
        LookAt lookAt = shot.camera().lookAt();
        if (lookAt == null) {
            return null;
        }
        Vector3f target = lookAt.resolve(context);
        return target == null ? null : Angles.lookAt(cameraPosition, target);
    }

    private static CameraState blend(CameraState a, CameraState b, float t) {
        return new CameraState(
                Interpolators.VECTOR3F.interpolate(a.position(), b.position(), t),
                Interpolators.QUATERNION_SLERP.interpolate(a.rotation(), b.rotation(), t),
                Interpolators.FLOAT.interpolate(a.fov(), b.fov(), t),
                Interpolators.FLOAT.interpolate(a.roll(), b.roll(), t));
    }

    @SubscribeEvent
    public static void onRenderTickStart(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || runtime == null) {
            return;
        }
        boolean playing = runtime.isPlaying();
        float partialTick = playing ? Minecraft.getInstance().getFrameTime() : 0f;
        int frameTick = Math.max(0, runtime.instance().currentTick() - 1);
        Timeline frameTimeline = runtime.instance().definition().timeline();
        com.dimalab.storymodengine.client.video.CutsceneVideo.apply(frameTimeline.video(), frameTick, partialTick, playing && !Minecraft.getInstance().isPaused(), runtime.instance().speed());
        if (!playing) {
            return;
        }
        CutsceneClipApplier.applyTime(frameTimeline.environment(), frameTick, partialTick);
        com.dimalab.storymodengine.client.postfx.LensFocus.INSTANCE.set(LENS_OWNER, focusAt(frameTimeline, frameTick, partialTick));
        lastFov = CAMERA.renderFrame(partialTick);
        lastRoll = CAMERA.roll(partialTick);
    }

    private static final String LENS_OWNER = "cutscene";

    public static com.dimalab.storymodengine.common.cinematic.curve.FocusState focusAt(Timeline timeline, int tick, float partialTick) {
        Shot shot = timeline.activeShot(tick);
        if (shot == null || !(shot.camera() instanceof com.dimalab.storymodengine.common.cinematic.curve.CurveCameraTrack track)) {
            return null;
        }
        return track.focusAt((tick + partialTick) / com.dimalab.storymodengine.common.cinematic.curve.CurveCameraTrack.TICKS_PER_SECOND);
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (CAMERA.isActive()) {
            event.setFOV(lastFov);
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (CAMERA.isActive()) {
            event.setRoll(lastRoll);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (CAMERA.isActive()) {
            event.setCanceled(true);
        }
    }
}

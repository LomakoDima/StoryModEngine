package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.cinematic.SkipPolicy;
import com.dimalab.storymodengine.common.cinematic.actor.ActorBinding;
import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.clip.Clip;
import com.dimalab.storymodengine.common.cinematic.keyframe.Keyframe;
import com.dimalab.storymodengine.common.cinematic.keyframe.KeyframeTrack;
import com.dimalab.storymodengine.common.cinematic.state.FadeState;
import com.dimalab.storymodengine.common.cinematic.state.Subtitle;
import com.dimalab.storymodengine.common.cinematic.track.ActionTrack;
import com.dimalab.storymodengine.common.cinematic.track.ActorTrack;
import com.dimalab.storymodengine.common.cinematic.track.AudioTrack;
import com.dimalab.storymodengine.common.cinematic.track.CameraTrack;
import com.dimalab.storymodengine.common.cinematic.track.EventTrack;
import com.dimalab.storymodengine.common.cinematic.track.FadeTrack;
import com.dimalab.storymodengine.common.cinematic.track.SubtitleTrack;
import com.dimalab.storymodengine.common.cinematic.track.Track;
import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.api.math.interp.Easing;
import com.dimalab.storymodengine.api.math.interp.Interpolator;
import com.dimalab.storymodengine.api.math.interp.Interpolators;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import com.dimalab.storymodengine.common.cinematic.track.VfxTrack;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CutsceneDefinition {

    private final ResourceLocation id;
    private final Timeline timeline;
    private final com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin origin;

    private CutsceneDefinition(ResourceLocation id, Timeline timeline,
                               com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin origin) {
        this.id = id;
        this.timeline = timeline;
        this.origin = origin;
    }

    public com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin origin() {
        return origin;
    }

    public static Builder define(ResourceLocation id) {
        return new Builder(id);
    }

    public ResourceLocation id() {
        return id;
    }

    public Timeline timeline() {
        return timeline;
    }

    @Override
    public String toString() {
        return "CutsceneDefinition[" + id + "]";
    }

    public static final class Builder {

        private final ResourceLocation id;
        private int durationTicks = -1;
        private final List<Shot> shots = new ArrayList<>();
        private final List<ActorTrack> actorTracks = new ArrayList<>();
        private final List<Subtitle> subtitles = new ArrayList<>();
        private final List<AudioTrack.Cue> audioCues = new ArrayList<>();
        private final List<VfxTrack.Cue> vfxCues = new ArrayList<>();
        private final List<Clip<FadeState>> fadeClips = new ArrayList<>();
        private final List<Trigger> triggers = new ArrayList<>();
        private final List<EventTrack.EventCue> eventCues = new ArrayList<>();
        private final List<ActionTrack.ActionCue> actionCues = new ArrayList<>();
        private final List<CutsceneMarker> markers = new ArrayList<>();
        private final List<com.dimalab.storymodengine.common.cinematic.track.PostFxTrack.Clip> postFxClips = new ArrayList<>();
        private final List<com.dimalab.storymodengine.common.cinematic.track.VideoTrack.Clip> videoClips = new ArrayList<>();
        private final List<com.dimalab.storymodengine.common.cinematic.track.TakeTrack.Clip> takeClips = new ArrayList<>();
        private com.dimalab.storymodengine.common.cinematic.curve.CastTrack cast = com.dimalab.storymodengine.common.cinematic.curve.CastTrack.EMPTY;
        private com.dimalab.storymodengine.common.cinematic.track.EnvironmentTrack environment =
                com.dimalab.storymodengine.common.cinematic.track.EnvironmentTrack.EMPTY;
        private SkipPolicy skipPolicy = SkipPolicy.SKIPPABLE;
        private String defaultSkipMarker;
        private com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin origin =
                com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin.IDENTITY;

        private Builder(ResourceLocation id) {
            this.id = id;
        }

        public Builder duration(int ticks) {
            this.durationTicks = ticks;
            return this;
        }

        public Builder origin(com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin origin) {
            this.origin = origin;
            return this;
        }

        public Builder shot(int startTick, int durationTicks, Shot.Transition transition, int transitionTicks,
                            com.dimalab.storymodengine.common.cinematic.track.CameraSource camera) {
            shots.add(new Shot(startTick, durationTicks, camera, transition, transitionTicks));
            return this;
        }

        public Builder shot(int startTick, int durationTicks, Consumer<CameraTrackBuilder> camera) {
            return shot(startTick, durationTicks, Shot.Transition.CUT, 0, camera);
        }

        public Builder shot(int startTick, int durationTicks, Shot.Transition transition, int transitionTicks, Consumer<CameraTrackBuilder> camera) {
            CameraTrackBuilder builder = new CameraTrackBuilder();
            camera.accept(builder);
            shots.add(new Shot(startTick, durationTicks, builder.build(), transition, transitionTicks));
            return this;
        }

        public Builder actor(String bindingName, Consumer<ActorTrackBuilder> actor) {
            ActorTrackBuilder builder = new ActorTrackBuilder();
            actor.accept(builder);
            actorTracks.add(builder.build(ActorBinding.named(bindingName)));
            return this;
        }

        public Builder subtitle(String text, int startTick, int durationTicks) {
            return subtitle(text, startTick, durationTicks, null);
        }

        public Builder subtitle(String text, int startTick, int durationTicks, String speaker) {
            subtitles.add(new Subtitle(text, startTick, startTick + durationTicks, speaker));
            return this;
        }

        public Builder subtitle(String text, int startTick, int durationTicks, String speaker,
                                 int fadeInTicks, int fadeOutTicks, int rgbColor, Subtitle.Position position) {
            subtitles.add(new Subtitle(text, startTick, startTick + durationTicks, speaker,
                    fadeInTicks, fadeOutTicks, rgbColor, position));
            return this;
        }

        public Builder sound(int tick, SoundEvent sound, float volume, float pitch) {
            audioCues.add(new AudioTrack.Cue(tick, sound, volume, pitch));
            return this;
        }

        public Builder sound(int tick, SoundEvent sound, float volume, float pitch, Vector3f position) {
            audioCues.add(new AudioTrack.Cue(tick, sound, volume, pitch, position));
            return this;
        }

        public Builder vfx(VfxTrack.Cue cue) {
            vfxCues.add(cue);
            return this;
        }

        public Builder fade(int startTick, int durationTicks, int rgbColor, float fromOpacity, float toOpacity) {
            return fade(startTick, durationTicks, rgbColor, fromOpacity, toOpacity, Easing.LINEAR);
        }

        public Builder fade(int startTick, int durationTicks, int rgbColor, float fromOpacity, float toOpacity, Easing easing) {
            if (durationTicks <= 0) {
                throw new IllegalStateException("Cutscene '" + id + "': fade duration must be positive");
            }
            Track<FadeState> content = (localTick, partialTick) -> {
                float t = Mth.clamp((localTick + partialTick) / durationTicks, 0f, 1f);
                float opacity = Interpolators.FLOAT.interpolate(fromOpacity, toOpacity, easing.apply(t));
                return new FadeState(rgbColor, opacity);
            };
            fadeClips.add(new Clip<>(startTick, durationTicks, content));
            return this;
        }

        public Builder trigger(int tick, ResourceLocation triggerId) {
            triggers.add(new Trigger(tick, triggerId));
            return this;
        }

        public Builder event(int tick, Supplier<Event> event) {
            eventCues.add(new EventTrack.EventCue(tick, event));
            return this;
        }

        public Builder action(int tick, Consumer<ServerPlayer> action) {
            actionCues.add(new ActionTrack.ActionCue(tick, action));
            return this;
        }

        public Builder marker(String name, int tick) {
            markers.add(new CutsceneMarker(name, tick));
            return this;
        }

        public Builder environment(com.dimalab.storymodengine.common.cinematic.track.EnvironmentTrack environment) {
            this.environment = environment;
            return this;
        }

        public Builder postFx(String preset, int startTick, int durationTicks, float strength) {
            postFxClips.add(new com.dimalab.storymodengine.common.cinematic.track.PostFxTrack.Clip(preset, startTick, durationTicks, strength));
            return this;
        }

        public Builder cast(com.dimalab.storymodengine.common.cinematic.curve.CastTrack cast) {
            this.cast = cast;
            return this;
        }

        public Builder take(com.dimalab.storymodengine.common.cinematic.track.TakeTrack.Clip clip) {
            takeClips.add(clip);
            return this;
        }

        public Builder video(com.dimalab.storymodengine.common.cinematic.track.VideoTrack.Clip clip) {
            videoClips.add(clip);
            return this;
        }

        public Builder skipPolicy(SkipPolicy policy) {
            this.skipPolicy = policy;
            return this;
        }

        public Builder defaultSkipMarker(String markerName) {
            this.defaultSkipMarker = markerName;
            return this;
        }

        public CutsceneDefinition build() {
            if (durationTicks <= 0) {
                throw new IllegalStateException("Cutscene '" + id + "': duration must be set to a positive tick count");
            }
            if (shots.isEmpty()) {
                throw new IllegalStateException("Cutscene '" + id + "': needs at least one shot() — call duration(...).shot(...) before build()");
            }
            Timeline timeline = new Timeline(durationTicks, shots, actorTracks,
                    new SubtitleTrack(subtitles), new AudioTrack(audioCues), new FadeTrack(fadeClips), triggers,
                    new EventTrack(eventCues), new ActionTrack(actionCues), markers, new VfxTrack(vfxCues), skipPolicy, defaultSkipMarker,
                    environment, new com.dimalab.storymodengine.common.cinematic.track.PostFxTrack(postFxClips),
                    new com.dimalab.storymodengine.common.cinematic.track.VideoTrack(videoClips),
                    new com.dimalab.storymodengine.common.cinematic.track.TakeTrack(takeClips), cast);
            return new CutsceneDefinition(id, timeline, origin);
        }
    }

    public static final class CameraTrackBuilder {

        private final List<Keyframe<Vector3f>> position = new ArrayList<>();
        private final List<Keyframe<Quaternionf>> rotation = new ArrayList<>();
        private final List<Keyframe<Float>> fov = new ArrayList<>();
        private final List<Keyframe<Float>> roll = new ArrayList<>();
        private LookAt lookAt;

        public CameraTrackBuilder position(int tick, Vector3f value) {
            return position(tick, value, Interpolators.VECTOR3F);
        }

        public CameraTrackBuilder position(int tick, Vector3f value, Interpolator<Vector3f> interpolator) {
            position.add(new Keyframe<>(tick, value, interpolator));
            return this;
        }

        public CameraTrackBuilder rotation(int tick, Quaternionf value) {
            return rotation(tick, value, Interpolators.QUATERNION_SLERP);
        }

        public CameraTrackBuilder rotation(int tick, Quaternionf value, Interpolator<Quaternionf> interpolator) {
            rotation.add(new Keyframe<>(tick, value, interpolator));
            return this;
        }

        public CameraTrackBuilder fov(int tick, float value) {
            return fov(tick, value, Interpolators.FLOAT);
        }

        public CameraTrackBuilder fov(int tick, float value, Interpolator<Float> interpolator) {
            fov.add(new Keyframe<>(tick, value, interpolator));
            return this;
        }

        public CameraTrackBuilder roll(int tick, float degrees) {
            return roll(tick, degrees, Interpolators.FLOAT);
        }

        public CameraTrackBuilder roll(int tick, float degrees, Interpolator<Float> interpolator) {
            roll.add(new Keyframe<>(tick, degrees, interpolator));
            return this;
        }

        public CameraTrackBuilder lookAt(LookAt target) {
            this.lookAt = target;
            return this;
        }

        private CameraTrack build() {
            if (position.isEmpty()) {
                throw new IllegalStateException("A camera shot needs at least one position(...) keyframe");
            }
            if (rotation.isEmpty()) {
                throw new IllegalStateException("A camera shot needs at least one rotation(...) keyframe");
            }
            List<Keyframe<Float>> fovOrDefault = fov.isEmpty()
                    ? List.of(new Keyframe<>(0, 70f, Interpolators.FLOAT))
                    : fov;
            List<Keyframe<Float>> rollOrDefault = roll.isEmpty()
                    ? List.of(new Keyframe<>(0, 0f, Interpolators.FLOAT))
                    : roll;
            return new CameraTrack(KeyframeTrack.of(position), KeyframeTrack.of(rotation),
                    KeyframeTrack.of(fovOrDefault), KeyframeTrack.of(rollOrDefault), lookAt);
        }
    }

    public static final class ActorTrackBuilder {

        private final List<Keyframe<Vector3f>> position = new ArrayList<>();
        private final List<Keyframe<Quaternionf>> rotation = new ArrayList<>();
        private final List<Keyframe<Boolean>> visibility = new ArrayList<>();
        private boolean authoritative = false;

        public ActorTrackBuilder position(int tick, Vector3f value) {
            return position(tick, value, Interpolators.VECTOR3F);
        }

        public ActorTrackBuilder position(int tick, Vector3f value, Interpolator<Vector3f> interpolator) {
            position.add(new Keyframe<>(tick, value, interpolator));
            return this;
        }

        public ActorTrackBuilder rotation(int tick, Quaternionf value) {
            return rotation(tick, value, Interpolators.QUATERNION_SLERP);
        }

        public ActorTrackBuilder rotation(int tick, Quaternionf value, Interpolator<Quaternionf> interpolator) {
            rotation.add(new Keyframe<>(tick, value, interpolator));
            return this;
        }

        public ActorTrackBuilder visible(int tick, boolean value) {
            visibility.add(new Keyframe<>(tick, value, Interpolators.step()));
            return this;
        }

        public ActorTrackBuilder authoritative() {
            this.authoritative = true;
            return this;
        }

        private ActorTrack build(ActorBinding binding) {
            KeyframeTrack<Vector3f> positionTrack = position.isEmpty() ? null : KeyframeTrack.of(position);
            KeyframeTrack<Quaternionf> rotationTrack = rotation.isEmpty() ? null : KeyframeTrack.of(rotation);
            KeyframeTrack<Boolean> visibilityTrack = visibility.isEmpty() ? null : KeyframeTrack.of(visibility);
            return new ActorTrack(binding, positionTrack, rotationTrack, visibilityTrack, authoritative);
        }
    }

    public static Vector3f pos(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }

    public static Quaternionf rot(float yawDegrees, float pitchDegrees) {
        return Angles.fromYawPitch(yawDegrees, pitchDegrees);
    }
}

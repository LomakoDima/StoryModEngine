package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.cinematic.SkipPolicy;
import com.dimalab.storymodengine.common.cinematic.track.ActionTrack;
import com.dimalab.storymodengine.common.cinematic.track.ActorTrack;
import com.dimalab.storymodengine.common.cinematic.track.AudioTrack;
import com.dimalab.storymodengine.common.cinematic.track.EnvironmentTrack;
import com.dimalab.storymodengine.common.cinematic.track.EventTrack;
import com.dimalab.storymodengine.common.cinematic.track.FadeTrack;
import com.dimalab.storymodengine.common.cinematic.track.PostFxTrack;
import com.dimalab.storymodengine.common.cinematic.track.SubtitleTrack;
import com.dimalab.storymodengine.common.cinematic.track.VfxTrack;

import java.util.List;

public final class Timeline {

    private final int durationTicks;
    private final List<Shot> shots;
    private final List<ActorTrack> actorTracks;
    private final SubtitleTrack subtitles;
    private final AudioTrack audio;
    private final FadeTrack fades;
    private final List<Trigger> triggers;
    private final EventTrack events;
    private final ActionTrack actions;
    private final List<CutsceneMarker> markers;
    private final VfxTrack vfx;
    private final SkipPolicy skipPolicy;
    private final String defaultSkipMarker;
    private final EnvironmentTrack environment;
    private final PostFxTrack postFx;
    private final com.dimalab.storymodengine.common.cinematic.track.VideoTrack video;
    private final com.dimalab.storymodengine.common.cinematic.track.TakeTrack takes;
    private final com.dimalab.storymodengine.common.cinematic.curve.CastTrack cast;

    Timeline(int durationTicks, List<Shot> shots, List<ActorTrack> actorTracks,
             SubtitleTrack subtitles, AudioTrack audio, FadeTrack fades, List<Trigger> triggers,
             EventTrack events, ActionTrack actions, List<CutsceneMarker> markers, VfxTrack vfx,
             SkipPolicy skipPolicy, String defaultSkipMarker, EnvironmentTrack environment, PostFxTrack postFx,
             com.dimalab.storymodengine.common.cinematic.track.VideoTrack video,
             com.dimalab.storymodengine.common.cinematic.track.TakeTrack takes,
             com.dimalab.storymodengine.common.cinematic.curve.CastTrack cast) {
        this.durationTicks = durationTicks;
        this.shots = List.copyOf(shots);
        this.actorTracks = List.copyOf(actorTracks);
        this.subtitles = subtitles;
        this.audio = audio;
        this.fades = fades;
        this.triggers = List.copyOf(triggers);
        this.events = events;
        this.actions = actions;
        this.markers = List.copyOf(markers);
        this.vfx = vfx;
        this.skipPolicy = skipPolicy;
        this.defaultSkipMarker = defaultSkipMarker;
        this.environment = environment == null ? EnvironmentTrack.EMPTY : environment;
        this.postFx = postFx == null ? PostFxTrack.EMPTY : postFx;
        this.video = video == null ? com.dimalab.storymodengine.common.cinematic.track.VideoTrack.EMPTY : video;
        this.takes = takes == null ? com.dimalab.storymodengine.common.cinematic.track.TakeTrack.EMPTY : takes;
        this.cast = cast == null ? com.dimalab.storymodengine.common.cinematic.curve.CastTrack.EMPTY : cast;
    }

    public com.dimalab.storymodengine.common.cinematic.curve.CastTrack cast() {
        return cast;
    }

    public com.dimalab.storymodengine.common.cinematic.track.TakeTrack takes() {
        return takes;
    }

    public com.dimalab.storymodengine.common.cinematic.track.VideoTrack video() {
        return video;
    }

    public EnvironmentTrack environment() {
        return environment;
    }

    public PostFxTrack postFx() {
        return postFx;
    }

    public int durationTicks() {
        return durationTicks;
    }

    public List<Shot> shots() {
        return shots;
    }

    public List<ActorTrack> actorTracks() {
        return actorTracks;
    }

    public SubtitleTrack subtitles() {
        return subtitles;
    }

    public AudioTrack audio() {
        return audio;
    }

    public FadeTrack fades() {
        return fades;
    }

    public List<Trigger> triggers() {
        return triggers;
    }

    public EventTrack events() {
        return events;
    }

    public ActionTrack actions() {
        return actions;
    }

    public List<CutsceneMarker> markers() {
        return markers;
    }

    public VfxTrack vfx() {
        return vfx;
    }

    public SkipPolicy skipPolicy() {
        return skipPolicy;
    }

    public String defaultSkipMarker() {
        return defaultSkipMarker;
    }

    public Shot activeShot(int tick) {
        for (Shot shot : shots) {
            if (shot.isActiveAt(tick)) {
                return shot;
            }
        }
        return null;
    }

    public Integer markerTick(String name) {
        for (CutsceneMarker marker : markers) {
            if (marker.name().equals(name)) {
                return marker.tick();
            }
        }
        return null;
    }
}

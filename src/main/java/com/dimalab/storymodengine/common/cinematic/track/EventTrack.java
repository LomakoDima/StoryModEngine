package com.dimalab.storymodengine.common.cinematic.track;

import com.dimalab.storymodengine.api.event.Event;

import java.util.List;
import java.util.function.Supplier;

public final class EventTrack {

    private final List<EventCue> cues;

    public EventTrack(List<EventCue> cues) {
        this.cues = List.copyOf(cues);
    }

    public List<EventCue> cues() {
        return cues;
    }

    public record EventCue(int tick, Supplier<Event> event) {
    }
}

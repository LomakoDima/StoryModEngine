package com.dimalab.storymodengine.common.event;

import com.dimalab.storymodengine.api.event.Event;
public record AnnotationProcessorEvent(String modId) implements Event {
}

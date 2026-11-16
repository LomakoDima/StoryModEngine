package com.dimalab.storymodengine.common.flow.node;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.event.EventPriority;
import com.dimalab.storymodengine.common.event.Events;
import com.dimalab.storymodengine.common.event.Subscription;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Timeout;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.util.function.BiPredicate;

public final class EventWaiter<E extends Event> extends Node {

    private final Class<E> eventType;
    private final BiPredicate<FlowContext, E> filter;
    private final Timeout timeout;

    private Subscription subscription;

    public EventWaiter(Class<E> eventType, BiPredicate<FlowContext, E> filter, Timeout timeout) {
        this.eventType = eventType;
        this.filter = filter;
        this.timeout = timeout;
    }

    @Override
    protected void onStart(FlowContext context) {
        subscription = Events.bus().subscribe(eventType, EventPriority.NORMAL, event -> {
            if (state() != NodeState.RUNNING || !filter.test(context, event)) {
                return;
            }
            EngineLog.channel("Flow").debug("EventWaiter: received {}", eventType.getSimpleName());
            unsubscribe();
            complete();
        });
        EngineLog.channel("Flow").debug("EventWaiter: waiting for {}", eventType.getSimpleName());
    }

    @Override
    protected void onTick(FlowContext context) {
        if (timeout.tick()) {
            EngineLog.channel("Flow").debug("EventWaiter: timed out waiting for {}", eventType.getSimpleName());
            unsubscribe();
            fail("timed out waiting for " + eventType.getSimpleName());
        }
    }

    @Override
    protected void onCancel(FlowContext context) {
        unsubscribe();
    }

    private void unsubscribe() {
        if (subscription != null) {
            subscription.unsubscribe();
            subscription = null;
        }
    }
}

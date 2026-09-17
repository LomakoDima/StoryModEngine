package com.dimalab.storymodengine.common.event;

import com.dimalab.storymodengine.api.event.CancellableEvent;
import com.dimalab.storymodengine.api.event.SubscribeEvent;
import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.api.event.EventPriority;
import com.dimalab.storymodengine.common.logging.EngineLog;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public final class EventBus {

    private static final MethodHandle CONSUMER_ACCEPT;

    static {
        try {
            CONSUMER_ACCEPT = MethodHandles.publicLookup().findVirtual(
                    Consumer.class, "accept", MethodType.methodType(void.class, Object.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final Map<Class<?>, List<RegisteredListener>> byEventType = new ConcurrentHashMap<>();
    private final Map<Class<?>, List<RegisteredListener>> dispatchCache = new ConcurrentHashMap<>();
    private final Object structuralLock = new Object();
    private final AtomicLong sequence = new AtomicLong();

    public int register(Object target) {
        Objects.requireNonNull(target, "target");
        Class<?> ownerClass = (target instanceof Class<?> c) ? c : target.getClass();
        Object invokeTarget = (target instanceof Class<?>) ? null : target;
        Object ownerKey = (target instanceof Class<?>) ? ownerClass : target;

        int count = 0;
        for (Method method : ownerClass.getDeclaredMethods()) {
            if (!method.isAnnotationPresent(SubscribeEvent.class)) {
                continue;
            }
            boolean isStatic = Modifier.isStatic(method.getModifiers());
            if (!isStatic && invokeTarget == null) {
                continue;
            }
            EventPriority priority = method.getAnnotation(SubscribeEvent.class).priority();
            if (bind(ownerClass, method, isStatic ? null : invokeTarget, priority, ownerKey)) {
                count++;
            }
        }
        return count;
    }

    public <E extends Event> Subscription subscribe(Class<E> eventType, EventPriority priority, Consumer<E> handler) {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(handler, "handler");

        MethodHandle invoker = CONSUMER_ACCEPT.bindTo(handler).asType(MethodType.methodType(void.class, Event.class));
        Object owner = new Object();
        RegisteredListener listener = new RegisteredListener(
                eventType, priority, sequence.incrementAndGet(), invoker, "lambda:" + eventType.getSimpleName(), owner);

        synchronized (structuralLock) {
            byEventType.computeIfAbsent(eventType, t -> new ArrayList<>()).add(listener);
            dispatchCache.clear();
        }
        EngineLog.channel("Events").debug("Subscribed lambda listener for {} (priority={})", eventType.getSimpleName(), priority);
        return () -> unregister(owner);
    }

    public void unregister(Object target) {
        Objects.requireNonNull(target, "target");
        Object ownerKey = target;
        synchronized (structuralLock) {
            for (List<RegisteredListener> listeners : byEventType.values()) {
                listeners.removeIf(l -> l.owner() == ownerKey);
            }
            dispatchCache.clear();
        }
        EngineLog.channel("Events").debug("Unregistered listeners owned by {}", describe(target));
    }

    public void post(Event event) {
        Objects.requireNonNull(event, "event");
        Class<?> eventClass = event.getClass();
        List<RegisteredListener> listeners = dispatchCache.computeIfAbsent(eventClass, this::computeDispatchOrder);

        if (listeners.isEmpty()) {
            EngineLog.channel("Events").trace("Posted {} — no listeners", eventClass.getSimpleName());
            return;
        }

        boolean cancellable = event instanceof CancellableEvent;
        int ran = 0;
        for (RegisteredListener listener : listeners) {
            if (cancellable && ((CancellableEvent) event).isCancelled()) {
                break;
            }
            try {
                listener.invoker().invokeExact(event);
                ran++;
            } catch (Throwable t) {
                EngineLog.channel("Events").warn(
                        "Listener {} threw handling {}, continuing: {}", listener.debugName(), eventClass.getSimpleName(), t.toString());
            }
        }
        EngineLog.channel("Events").trace("Posted {} → {}/{} listener(s) ran", eventClass.getSimpleName(), ran, listeners.size());
    }

    private boolean bind(Class<?> ownerClass, Method method, Object invokeTarget, EventPriority priority, Object ownerKey) {
        Class<?>[] params = method.getParameterTypes();
        if (params.length != 1) {
            EngineLog.channel("Events").warn(
                    "Skipping @SubscribeEvent {}.{} — must declare exactly one parameter",
                    ownerClass.getSimpleName(), method.getName());
            return false;
        }
        Class<?> eventType = params[0];
        if (!Event.class.isAssignableFrom(eventType)) {
            EngineLog.channel("Events").warn(
                    "Skipping @SubscribeEvent {}.{} — parameter {} does not implement Event",
                    ownerClass.getSimpleName(), method.getName(), eventType.getSimpleName());
            return false;
        }
        if (method.getReturnType() != void.class) {
            EngineLog.channel("Events").warn(
                    "Skipping @SubscribeEvent {}.{} — listener methods must return void",
                    ownerClass.getSimpleName(), method.getName());
            return false;
        }

        MethodHandle invoker;
        try {
            method.setAccessible(true);
            MethodHandle raw = MethodHandles.lookup().unreflect(method);
            invoker = invokeTarget == null
                    ? raw.asType(MethodType.methodType(void.class, Event.class))
                    : raw.bindTo(invokeTarget).asType(MethodType.methodType(void.class, Event.class));
        } catch (Exception e) {
            EngineLog.channel("Events").warn(
                    "Skipping @SubscribeEvent {}.{} — not invocable: {}",
                    ownerClass.getSimpleName(), method.getName(), e.toString());
            return false;
        }

        RegisteredListener listener = new RegisteredListener(
                eventType, priority, sequence.incrementAndGet(), invoker,
                ownerClass.getSimpleName() + "." + method.getName(), ownerKey);

        synchronized (structuralLock) {
            byEventType.computeIfAbsent(eventType, t -> new ArrayList<>()).add(listener);
            dispatchCache.clear();
        }
        EngineLog.channel("Events").debug(
                "Registered listener {} ({}, priority={})", listener.debugName(), eventType.getSimpleName(), priority);
        return true;
    }

    private List<RegisteredListener> computeDispatchOrder(Class<?> eventClass) {
        Set<Class<?>> supertypes = new LinkedHashSet<>();
        collectEventSupertypes(eventClass, supertypes);

        List<RegisteredListener> collected = new ArrayList<>();
        for (Class<?> type : supertypes) {
            List<RegisteredListener> exact = byEventType.get(type);
            if (exact != null) {
                collected.addAll(exact);
            }
        }
        collected.sort(Comparator.comparing(RegisteredListener::priority).thenComparingLong(RegisteredListener::sequence));
        return List.copyOf(collected);
    }

    private static void collectEventSupertypes(Class<?> type, Set<Class<?>> out) {
        if (type == null || !Event.class.isAssignableFrom(type) || !out.add(type)) {
            return;
        }
        collectEventSupertypes(type.getSuperclass(), out);
        for (Class<?> iface : type.getInterfaces()) {
            collectEventSupertypes(iface, out);
        }
    }

    private static String describe(Object target) {
        return target instanceof Class<?> c ? c.getSimpleName() : target.getClass().getSimpleName() + "@instance";
    }

    private record RegisteredListener(
            Class<?> declaredEventType,
            EventPriority priority,
            long sequence,
            MethodHandle invoker,
            String debugName,
            Object owner) {
    }
}

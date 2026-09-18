package com.dimalab.storymodengine.common.trigger;

import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;

import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.common.flow.Flow;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;
import java.util.function.Function;

public final class Trigger {

    public static final int TIME_CHECK_WINDOW_TICKS = 20;

    private final ResourceLocation id;
    private final TriggerKind kind;

    private final Vec3 center;
    private final double radius;
    private final AABB aabb;
    private final String zoneName;
    private final boolean whenExited;

    private final int atTime;
    private final int fromTime;
    private final int toTime;

    private final Class<? extends Event> eventType;
    private final Function<Object, ServerPlayer> playerExtractor;

    private final TriggerPolicy policy;
    private final boolean persistent;
    private final Flow flow;

    private volatile boolean enabled = true;

    private Trigger(Builder builder) {
        this.id = builder.id;
        this.kind = builder.kind;
        this.center = builder.center;
        this.radius = builder.radius;
        this.aabb = builder.aabb;
        this.zoneName = builder.zoneName;
        this.whenExited = builder.whenExited;
        this.atTime = builder.atTime;
        this.fromTime = builder.fromTime;
        this.toTime = builder.toTime;
        this.eventType = builder.eventType;
        this.playerExtractor = builder.playerExtractor;
        this.policy = builder.policy;
        this.persistent = builder.persistent;
        this.flow = Objects.requireNonNull(builder.flow, "Trigger '" + builder.id + "': .run(flow) was never called");
    }

    public static Builder location(String id) {
        return new Builder(id, TriggerKind.LOCATION);
    }

    public static Builder time(String id) {
        return new Builder(id, TriggerKind.TIME);
    }

    public static Builder event(String id) {
        return new Builder(id, TriggerKind.EVENT);
    }

    public ResourceLocation id() {
        return id;
    }

    public TriggerKind kind() {
        return kind;
    }

    public TriggerPolicy policy() {
        return policy;
    }

    public boolean persistent() {
        return persistent;
    }

    public boolean whenExited() {
        return whenExited;
    }

    public Class<? extends Event> eventType() {
        return eventType;
    }

    public Function<Object, ServerPlayer> playerExtractor() {
        return playerExtractor;
    }

    public Flow flow() {
        return flow;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean containsPosition(Vec3 pos) {
        if (zoneName != null) {
            ZoneRegistry.Zone zone = ZoneRegistry.get(zoneName);
            return zone != null && zone.contains(pos);
        }
        if (aabb != null) {
            return aabb.contains(pos);
        }
        double dx = pos.x - center.x;
        double dy = pos.y - center.y;
        double dz = pos.z - center.z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    public boolean matchesTime(int dayTime) {
        if (atTime >= 0) {
            int windowEnd = (atTime + TIME_CHECK_WINDOW_TICKS) % 24000;
            return inWindow(dayTime, atTime, windowEnd);
        }
        if (fromTime >= 0) {
            return inWindow(dayTime, fromTime, toTime);
        }
        return false;
    }

    private static boolean inWindow(int t, int from, int to) {
        return from <= to ? (t >= from && t <= to) : (t >= from || t <= to);
    }

    @Override
    public String toString() {
        return "Trigger{" + id + " " + kind + " " + policy + (persistent ? " persistent" : "") + (enabled ? "" : " disabled") + "}";
    }

    public static final class Builder {

        private final ResourceLocation id;
        private final TriggerKind kind;

        private Vec3 center;
        private double radius;
        private AABB aabb;
        private String zoneName;
        private boolean whenExited;

        private int atTime = -1;
        private int fromTime = -1;
        private int toTime = -1;

        private Class<? extends Event> eventType;
        private Function<Object, ServerPlayer> playerExtractor;

        private TriggerPolicy policy = TriggerPolicy.REPEAT;
        private boolean persistent;
        private Flow flow;

        private Builder(String id, TriggerKind kind) {
            this.id = id.contains(":") ? new ResourceLocation(id) : new ResourceLocation("storymodengine", id);
            this.kind = kind;
        }

        public Builder radius(Vec3 center, double radius) {
            this.center = center;
            this.radius = radius;
            this.aabb = null;
            return this;
        }

        public Builder radius(BlockPos center, double radius) {
            return radius(Vec3.atCenterOf(center), radius);
        }

        public Builder zone(String name) {
            this.zoneName = name;
            this.center = null;
            this.aabb = null;
            return this;
        }

        public Builder aabb(BlockPos min, BlockPos max) {
            this.aabb = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
            this.center = null;
            return this;
        }

        public Builder whenEntered() {
            this.whenExited = false;
            return this;
        }

        public Builder whenExited() {
            this.whenExited = true;
            return this;
        }

        public Builder at(int dayTime) {
            this.atTime = dayTime;
            this.fromTime = -1;
            return this;
        }

        public Builder between(int fromTime, int toTime) {
            this.fromTime = fromTime;
            this.toTime = toTime;
            this.atTime = -1;
            return this;
        }

        public <E extends Event> Builder on(Class<E> eventType) {
            this.eventType = eventType;
            this.playerExtractor = EventPlayerExtractor.tryFind(eventType);
            return this;
        }

        @SuppressWarnings("unchecked")
        public <E extends Event> Builder on(Class<E> eventType, Function<E, ServerPlayer> playerExtractor) {
            this.eventType = eventType;
            this.playerExtractor = playerExtractor == null ? null : event -> playerExtractor.apply((E) event);
            return this;
        }

        public Builder once() {
            this.policy = TriggerPolicy.ONCE;
            return this;
        }

        public Builder repeat() {
            this.policy = TriggerPolicy.REPEAT;
            return this;
        }

        public Builder persistent() {
            this.persistent = true;
            return this;
        }

        public Trigger run(Flow flow) {
            this.flow = flow;
            return new Trigger(this);
        }
    }
}

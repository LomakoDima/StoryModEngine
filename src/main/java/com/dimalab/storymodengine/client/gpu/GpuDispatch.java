package com.dimalab.storymodengine.client.gpu;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public final class GpuDispatch {

    private static final Map<String, Timer> TIMERS = new HashMap<>();
    private static int dispatchesThisFrame;
    private static int dispatchesLastFrame;

    private GpuDispatch() {
    }

    public static void dispatch(ComputeProgram program, int count) {
        if (count <= 0) return;
        dispatchGroups(program.groupsFor(count), 1, 1);
    }

    public static void dispatchGroups(int x, int y, int z) {
        int limit = Math.max(1, SmeGpuCaps.maxGroupX());
        GL43.glDispatchCompute(Math.min(x, limit), y, z);
        dispatchesThisFrame++;
    }

    public static void barrier(int bits) {
        GL42.glMemoryBarrier(bits);
    }

    public static void storageBarrier() {
        GL42.glMemoryBarrier(GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    public static void vertexBarrier() {
        GL42.glMemoryBarrier(GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    public static void drawBarrier() {
        GL42.glMemoryBarrier(GL42.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL42.GL_COMMAND_BARRIER_BIT
                | GL42.GL_ELEMENT_ARRAY_BARRIER_BIT | GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    public static void frame() {
        dispatchesLastFrame = dispatchesThisFrame;
        dispatchesThisFrame = 0;
        for (Timer timer : TIMERS.values()) timer.collect();
    }

    public static int dispatchesLastFrame() {
        return dispatchesLastFrame;
    }

    public static void begin(String label) {
        if (!SmeGpuCaps.timerQuery()) return;
        TIMERS.computeIfAbsent(label, Timer::new).begin();
    }

    public static void end(String label) {
        Timer timer = TIMERS.get(label);
        if (timer != null) timer.end();
    }

    public static Map<String, Double> timings() {
        Map<String, Double> out = new HashMap<>();
        TIMERS.forEach((label, timer) -> out.put(label, timer.millis));
        return out;
    }

    private static final class Timer {
        private static final int MAX_PENDING = 64;

        private final String label;
        private final ArrayDeque<int[]> pending = new ArrayDeque<>();
        private final ArrayDeque<int[]> free = new ArrayDeque<>();
        private int[] active;
        private double millis;

        private Timer(String label) {
            this.label = label;
        }

        void begin() {
            if (active != null || pending.size() >= MAX_PENDING) return;
            active = free.isEmpty() ? new int[]{GL15.glGenQueries(), GL15.glGenQueries()} : free.pop();
            GL33.glQueryCounter(active[0], GL33.GL_TIMESTAMP);
        }

        void end() {
            if (active == null) return;
            GL33.glQueryCounter(active[1], GL33.GL_TIMESTAMP);
            pending.add(active);
            active = null;
        }

        void collect() {
            double accumulated = 0;
            boolean any = false;
            while (!pending.isEmpty()) {
                int[] pair = pending.peek();
                if (GL15.glGetQueryObjecti(pair[1], GL15.GL_QUERY_RESULT_AVAILABLE) == GL11.GL_FALSE) break;
                long start = GL33.glGetQueryObjecti64(pair[0], GL15.GL_QUERY_RESULT);
                long end = GL33.glGetQueryObjecti64(pair[1], GL15.GL_QUERY_RESULT);
                accumulated += Math.max(0L, end - start) / 1_000_000.0;
                free.push(pending.poll());
                any = true;
            }
            if (any) millis = accumulated;
        }
    }
}

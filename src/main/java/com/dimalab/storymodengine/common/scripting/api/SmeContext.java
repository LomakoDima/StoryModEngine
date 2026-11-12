package com.dimalab.storymodengine.common.scripting.api;

import com.dimalab.storymodengine.common.flow.FlowContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SmeContext {

    public static final String SELF = "self";
    public static final String PLAYER = "player";
    public static final String TARGET = "target";
    public static final String ATTACKER = "attacker";
    public static final String ITEM = "item";
    public static final String WORLD = "world";

    public static final List<String> NAMES = List.of(SELF, PLAYER, TARGET, ATTACKER, ITEM, WORLD);

    private static final String PREFIX = "sme:";
    private static final String LOCAL = "let:";

    private SmeContext() {
    }

    public static boolean isName(String name) {
        return NAMES.contains(name);
    }

    public static Object get(FlowContext context, String name) {
        if (PLAYER.equals(name)) return context.player();
        if (WORLD.equals(name)) return context.player() == null ? null : context.player().serverLevel();
        return context.get(PREFIX + name);
    }

    public static Object local(FlowContext context, String name) {
        return context.get(LOCAL + name);
    }

    public static void setLocal(FlowContext context, String name, Object value) {
        context.put(LOCAL + name, value);
    }

    public static Map<String, Object> of(Object... pairs) {
        Map<String, Object> out = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (pairs[i + 1] != null) out.put(PREFIX + pairs[i], pairs[i + 1]);
        }
        return out;
    }
}

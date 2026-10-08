package com.dimalab.storymodengine.common.scripting.command;

import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.server.level.ServerPlayer;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class StoryCommandRegistry {

    private static final Map<String, CommandHandle> COMMANDS = new ConcurrentHashMap<>();

    private StoryCommandRegistry() {
    }

    public static void register(String name, Method method) {
        try {
            method.setAccessible(true);
            MethodHandle handle = MethodHandles.lookup().unreflect(method);
            List<Class<?>> paramTypes = List.of(method.getParameterTypes()).subList(1, method.getParameterCount());
            List<String> paramNames = new ArrayList<>();
            java.lang.reflect.Parameter[] parameters = method.getParameters();
            for (int i = 1; i < parameters.length; i++) {
                paramNames.add(parameters[i].isNamePresent() ? parameters[i].getName() : "arg" + i);
            }
            COMMANDS.put(name, new CommandHandle(handle, paramTypes, paramNames));
        } catch (ReflectiveOperationException e) {
            EngineLog.channel("SME").warn("Failed to bind @StoryCommand '{}': {}", name, e.toString());
        }
    }

    public static Map<String, CommandHandle> all() {
        return Map.copyOf(COMMANDS);
    }

    public static CommandHandle get(String name) {
        return COMMANDS.get(name);
    }

    public static void invoke(String name, ServerPlayer player, List<Object> coercedArgs) {
        CommandHandle handle = COMMANDS.get(name);
        if (handle == null) {
            EngineLog.channel("SME").error("Unknown story command '{}'", name);
            return;
        }
        try {
            List<Object> all = new ArrayList<>(coercedArgs.size() + 1);
            all.add(player);
            all.addAll(coercedArgs);
            handle.handle().invokeWithArguments(all);
        } catch (Throwable t) {
            EngineLog.channel("SME").error("Story command '" + name + "' threw", t);
        }
    }

    public record CommandHandle(MethodHandle handle, List<Class<?>> paramTypes, List<String> paramNames) {

        public String signature() {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < paramTypes.size(); i++) {
                if (i > 0) out.append(' ');
                out.append('<').append(i < paramNames.size() ? paramNames.get(i) : "arg").append(": ").append(paramTypes.get(i).getSimpleName()).append('>');
            }
            return out.toString();
        }
    }
}

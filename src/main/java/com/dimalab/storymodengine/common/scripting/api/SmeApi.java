package com.dimalab.storymodengine.common.scripting.api;

import com.dimalab.storymodengine.api.scripting.annotation.SmeMember;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Task;
import com.dimalab.storymodengine.common.item.ItemEvents;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.scripting.command.StoryCommandRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

public final class SmeApi {

    public static final String GLOBAL = "";
    public static final String PLAYER = "player";
    public static final String NPC = "npc";
    public static final String ENTITY = "entity";
    public static final String ITEM = "item";
    public static final String POS = "pos";
    public static final String WORLD = "world";

    public interface Invoker {
        Object invoke(FlowContext context, Object self, List<Object> args) throws Throwable;
    }

    public record Member(String type, String name, boolean property, List<Class<?>> paramTypes, List<String> paramNames,
                         Class<?> returnType, boolean awaitable, String doc, Invoker invoker) {

        public String signature() {
            if (property) return name + result();
            StringBuilder out = new StringBuilder(name).append('(');
            for (int i = 0; i < paramTypes.size(); i++) {
                if (i > 0) out.append(", ");
                out.append(i < paramNames.size() ? paramNames.get(i) : "arg" + i);
            }
            return out.append(')').append(result()).toString();
        }

        private String result() {
            String type = typeOfClass(returnType);
            if (type != null) return " → " + type;
            if (returnType == boolean.class || returnType == Boolean.class) return " → bool";
            if (returnType == String.class) return " → text";
            if (returnType == void.class || returnType == Void.class || Task.class.isAssignableFrom(returnType)) return "";
            if (returnType == Object.class) return "";
            return " → number";
        }
    }

    private static final Map<String, Map<String, Member>> MEMBERS = new ConcurrentHashMap<>();
    private static final Map<String, String> PARENTS = Map.of(PLAYER, ENTITY, NPC, ENTITY);
    private static final Map<String, String> COMMAND_PREFIX = Map.of(NPC, "npc_", ENTITY, "entity_");
    private static final Map<String, BiFunction<FlowContext, List<Object>, Task>> AWAITABLE_COMMANDS = new ConcurrentHashMap<>();

    private SmeApi() {
    }

    public static void register(Member member) {
        MEMBERS.computeIfAbsent(member.type(), type -> new ConcurrentHashMap<>()).put(member.name(), member);
    }

    public static void awaitableCommand(String command, BiFunction<FlowContext, List<Object>, Task> task) {
        AWAITABLE_COMMANDS.put(command, task);
    }

    public static int registerAll(Class<?> owner) {
        int count = 0;
        for (Method method : owner.getDeclaredMethods()) {
            SmeMember annotation = method.getAnnotation(SmeMember.class);
            if (annotation == null) continue;
            Member member = bind(owner, method, annotation);
            if (member != null) {
                register(member);
                count++;
            }
        }
        return count;
    }

    private static Member bind(Class<?> owner, Method method, SmeMember annotation) {
        if (!Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())) {
            return skip(owner, method, "must be public static");
        }
        Class<?>[] params = method.getParameterTypes();
        boolean global = annotation.on().isEmpty();
        int fixed = global ? 1 : 2;
        if (params.length < fixed || params[0] != FlowContext.class) {
            return skip(owner, method, "must start with (FlowContext" + (global ? ")" : ", self)"));
        }
        if (annotation.property() && params.length != fixed) {
            return skip(owner, method, "a property takes no arguments");
        }
        Class<?> selfType = global ? null : params[1];
        List<Class<?>> types = new ArrayList<>();
        List<String> names = new ArrayList<>();
        Parameter[] parameters = method.getParameters();
        for (int i = fixed; i < params.length; i++) {
            types.add(params[i]);
            names.add(parameters[i].isNamePresent() ? parameters[i].getName() : "arg" + (i - fixed + 1));
        }
        MethodHandle handle;
        try {
            method.setAccessible(true);
            handle = MethodHandles.lookup().unreflect(method);
        } catch (IllegalAccessException e) {
            return skip(owner, method, e.toString());
        }
        Invoker invoker = (context, self, args) -> {
            List<Object> all = new ArrayList<>(args.size() + 2);
            all.add(context);
            if (!global) {
                if (!selfType.isInstance(self)) return null;
                all.add(self);
            }
            all.addAll(args);
            return handle.invokeWithArguments(all);
        };
        return new Member(annotation.on(), annotation.value(), annotation.property(), List.copyOf(types), List.copyOf(names),
                method.getReturnType(), Task.class.isAssignableFrom(method.getReturnType()), annotation.doc(), invoker);
    }

    private static Member skip(Class<?> owner, Method method, String reason) {
        EngineLog.channel("SME").warn("Skipping @SmeMember {}.{} — {}", owner.getSimpleName(), method.getName(), reason);
        return null;
    }

    public static Member find(String type, String name) {
        String current = type;
        while (current != null) {
            Map<String, Member> members = MEMBERS.get(current);
            Member member = members == null ? null : members.get(name);
            if (member == null) member = bridged(current, name);
            if (member != null) return member;
            current = PARENTS.get(current);
        }
        return null;
    }

    public static Member global(String name) {
        Map<String, Member> members = MEMBERS.get(GLOBAL);
        Member member = members == null ? null : members.get(name);
        if (member != null) return member;
        StoryCommandRegistry.CommandHandle handle = StoryCommandRegistry.get(name);
        if (handle == null) return null;
        return commandMember(GLOBAL, name, name, handle, 0);
    }

    private static Member bridged(String type, String name) {
        String prefix = COMMAND_PREFIX.get(type);
        if (prefix == null) return null;
        String command = prefix + name;
        StoryCommandRegistry.CommandHandle handle = StoryCommandRegistry.get(command);
        if (handle == null || handle.paramTypes().isEmpty() || handle.paramTypes().get(0) != String.class) return null;
        return commandMember(type, name, command, handle, 1);
    }

    private static Member commandMember(String type, String name, String command, StoryCommandRegistry.CommandHandle handle, int skip) {
        List<Class<?>> types = List.copyOf(handle.paramTypes().subList(skip, handle.paramTypes().size()));
        List<String> names = List.copyOf(handle.paramNames().subList(skip, handle.paramNames().size()));
        BiFunction<FlowContext, List<Object>, Task> task = AWAITABLE_COMMANDS.get(command);
        Invoker invoker = (context, self, args) -> {
            List<Object> all = new ArrayList<>(args.size() + 1);
            if (skip == 1) {
                if (!(self instanceof Entity entity)) return null;
                all.add(entity.getStringUUID());
            }
            all.addAll(args);
            StoryCommandRegistry.invoke(command, context.player(), all);
            return task == null ? null : task.apply(context, all);
        };
        return new Member(type, name, false, types, names, task == null ? void.class : Task.class, task != null, "", invoker);
    }

    public static List<Member> members(String type) {
        Map<String, Member> out = new TreeMap<>();
        String current = type;
        while (current != null) {
            Map<String, Member> members = MEMBERS.get(current);
            if (members != null) members.forEach(out::putIfAbsent);
            String prefix = COMMAND_PREFIX.get(current);
            if (prefix != null) {
                for (String command : StoryCommandRegistry.all().keySet()) {
                    if (!command.startsWith(prefix)) continue;
                    String name = command.substring(prefix.length());
                    if (out.containsKey(name)) continue;
                    Member member = bridged(current, name);
                    if (member != null) out.put(name, member);
                }
            }
            current = PARENTS.get(current);
        }
        return new ArrayList<>(out.values());
    }

    public static List<Member> globals() {
        Map<String, Member> members = MEMBERS.get(GLOBAL);
        return members == null ? List.of() : new ArrayList<>(new TreeMap<>(members).values());
    }

    public static String typeOf(Object value) {
        if (value instanceof ServerPlayer) return PLAYER;
        if (value instanceof NpcEntity) return NPC;
        if (value instanceof Entity) return ENTITY;
        if (value instanceof ItemEvents.Context) return ITEM;
        if (value instanceof Vec3) return POS;
        if (value instanceof ServerLevel) return WORLD;
        return null;
    }

    public static String typeOfClass(Class<?> type) {
        if (type == null) return null;
        if (ServerPlayer.class.isAssignableFrom(type)) return PLAYER;
        if (NpcEntity.class.isAssignableFrom(type)) return NPC;
        if (Entity.class.isAssignableFrom(type)) return ENTITY;
        if (ItemEvents.Context.class.isAssignableFrom(type)) return ITEM;
        if (Vec3.class.isAssignableFrom(type)) return POS;
        if (ServerLevel.class.isAssignableFrom(type)) return WORLD;
        return null;
    }

    public static Object invoke(Member member, FlowContext context, Object self, List<Object> args, String label) {
        List<Object> actual = args;
        if (actual.size() != member.paramTypes().size()) {
            actual = SmeValues.expandPositions(args);
        }
        if (actual.size() != member.paramTypes().size()) {
            EngineLog.channel("SME").warn("{}: expects {} argument(s), got {}", label, member.paramTypes().size(), args.size());
            return null;
        }
        List<Object> coerced = new ArrayList<>(actual.size());
        for (int i = 0; i < actual.size(); i++) {
            coerced.add(SmeValues.coerce(actual.get(i), member.paramTypes().get(i)));
        }
        try {
            return SmeValues.normalize(member.invoker().invoke(context, self, coerced));
        } catch (Throwable t) {
            EngineLog.channel("SME").error(label + " threw", t);
            return null;
        }
    }
}

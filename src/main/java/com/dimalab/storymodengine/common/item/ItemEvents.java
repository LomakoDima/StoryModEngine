package com.dimalab.storymodengine.common.item;

import com.dimalab.storymodengine.common.flow.FlowManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ItemEvents {

    public enum Event {
        USE("onUse"), HIT("onHit"), MINE("onMine"), EAT("onEat"), TICK("onTick");

        public final String keyword;

        Event(String keyword) {
            this.keyword = keyword;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Event byKeyword(String keyword) {
            for (Event event : values()) {
                if (event.keyword.equals(keyword)) return event;
            }
            return null;
        }
    }

    public record Scripts(int cooldown, int tickInterval, Map<Event, ResourceLocation> flows) {
        public boolean has(Event event) {
            return flows.containsKey(event);
        }
    }

    public record Context(Event event, ItemStack stack, InteractionHand hand, UUID target, BlockPos pos) {
        public Entity target(ServerPlayer player) {
            if (target == null) return null;
            return player.serverLevel().getEntity(target);
        }
    }

    private static final Map<ResourceLocation, Scripts> SCRIPTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Context> CONTEXTS = new ConcurrentHashMap<>();

    private ItemEvents() {
    }

    public static void reset() {
        SCRIPTS.clear();
    }

    public static void register(ResourceLocation itemId, int cooldown, int tickInterval, Map<Event, ResourceLocation> flows) {
        SCRIPTS.put(itemId, new Scripts(cooldown, tickInterval, new EnumMap<>(flows.isEmpty() ? Map.of() : flows)));
    }

    public static Scripts scripts(ResourceLocation itemId) {
        return SCRIPTS.get(itemId);
    }

    public static Map<ResourceLocation, Scripts> all() {
        return Map.copyOf(SCRIPTS);
    }

    public static ResourceLocation flowId(ResourceLocation itemId, Event event) {
        return new ResourceLocation("storymodengine", "item_event/" + itemId.getNamespace() + "/" + itemId.getPath() + "/" + event.id());
    }

    public static boolean has(ItemStack stack, Event event) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        Scripts scripts = id == null ? null : SCRIPTS.get(id);
        return scripts != null && scripts.has(event);
    }

    public static int tickInterval(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        Scripts scripts = id == null ? null : SCRIPTS.get(id);
        return scripts == null ? 20 : Math.max(1, scripts.tickInterval());
    }

    public static boolean fire(Event event, ServerPlayer player, ItemStack stack, InteractionHand hand, LivingEntity target, BlockPos pos) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        Scripts scripts = id == null ? null : SCRIPTS.get(id);
        if (scripts == null || !scripts.has(event)) return false;
        if (event == Event.USE) {
            if (player.getCooldowns().isOnCooldown(stack.getItem())) return false;
            if (scripts.cooldown() > 0) player.getCooldowns().addCooldown(stack.getItem(), scripts.cooldown());
        }
        CONTEXTS.put(player.getUUID(), new Context(event, stack, hand, target == null ? null : target.getUUID(), pos));
        FlowManager.start(scripts.flows().get(event), player, com.dimalab.storymodengine.common.scripting.api.SmeContext.of(
                com.dimalab.storymodengine.common.scripting.api.SmeContext.ITEM, CONTEXTS.get(player.getUUID()),
                com.dimalab.storymodengine.common.scripting.api.SmeContext.TARGET, target));
        return true;
    }

    public static Context context(ServerPlayer player) {
        return CONTEXTS.get(player.getUUID());
    }

    public static void forget(ServerPlayer player) {
        CONTEXTS.remove(player.getUUID());
    }
}

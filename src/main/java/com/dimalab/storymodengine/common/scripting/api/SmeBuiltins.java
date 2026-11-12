package com.dimalab.storymodengine.common.scripting.api;

import com.dimalab.storymodengine.api.scripting.annotation.SmeMember;
import com.dimalab.storymodengine.common.actor.ActorStoryCommands;
import com.dimalab.storymodengine.common.entity.npc.NpcDestroyBlockTask;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.entity.npc.NpcLookup;
import com.dimalab.storymodengine.common.entity.npc.NpcMoveToTask;
import com.dimalab.storymodengine.common.entity.search.EntitySearch;
import com.dimalab.storymodengine.common.flow.FlowContext;
import com.dimalab.storymodengine.common.flow.Scope;
import com.dimalab.storymodengine.common.item.ItemEvents;
import com.dimalab.storymodengine.common.logging.EngineLog;
import com.dimalab.storymodengine.common.quest.QuestSystem;
import com.dimalab.storymodengine.common.scripting.command.BuiltinStoryCommands;
import com.dimalab.storymodengine.common.scripting.registry.ScriptingRegistryFacade;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

public final class SmeBuiltins {

    private static boolean bootstrapped;

    private SmeBuiltins() {
    }

    public static synchronized void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;
        SmeApi.registerAll(SmeBuiltins.class);
        SmeApi.awaitableCommand("npc_move_to", (context, args) -> {
            String npc = (String) args.get(0);
            rememberGeneration(context, npc);
            return new NpcMoveToTask(npc, new Vec3((double) args.get(1), (double) args.get(2), (double) args.get(3)));
        });
        SmeApi.awaitableCommand("npc_move_to_waypoint", (context, args) -> {
            String npc = (String) args.get(0);
            rememberGeneration(context, npc);
            return new NpcMoveToTask(npc, ActorStoryCommands.waypointOrOrigin((String) args.get(1)));
        });
        SmeApi.awaitableCommand("npc_break_block", (context, args) -> {
            String npc = (String) args.get(0);
            rememberGeneration(context, npc);
            return new NpcDestroyBlockTask(npc);
        });
    }

    private static void rememberGeneration(FlowContext context, String npcName) {
        NpcEntity npc = NpcLookup.resolve(context.player().serverLevel(), npcName);
        context.setVariable(Scope.INSTANCE, NpcMoveToTask.GENERATION_KEY, npc != null ? npc.movementGeneration() : -1L);
    }

    private static ResourceLocation id(String raw) {
        return ResourceLocation.tryParse(raw.contains(":") ? raw : "minecraft:" + raw);
    }

    private static Item item(String raw) {
        ResourceLocation id = id(raw);
        Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            EngineLog.channel("SME").warn("unknown item id '{}'", raw);
            return null;
        }
        return item;
    }

    private static MobEffect effect(String raw) {
        ResourceLocation id = id(raw);
        MobEffect effect = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
        if (effect == null) EngineLog.channel("SME").warn("unknown effect '{}'", raw);
        return effect;
    }

    private static long countItem(ServerPlayer player, Item item) {
        long total = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    @SmeMember(on = SmeApi.PLAYER, value = "name", property = true, doc = "ник игрока")
    public static String playerName(FlowContext fc, ServerPlayer self) {
        return self.getGameProfile().getName();
    }

    @SmeMember(on = SmeApi.PLAYER, value = "level", property = true, doc = "уровень опыта")
    public static long playerLevel(FlowContext fc, ServerPlayer self) {
        return self.experienceLevel;
    }

    @SmeMember(on = SmeApi.PLAYER, value = "sneaking", property = true, doc = "игрок крадётся")
    public static boolean playerSneaking(FlowContext fc, ServerPlayer self) {
        return self.isShiftKeyDown();
    }

    @SmeMember(on = SmeApi.PLAYER, value = "has", doc = "есть ли в инвентаре не меньше count предметов")
    public static boolean playerHas(FlowContext fc, ServerPlayer self, String item, int count) {
        Item resolved = item(item);
        return resolved != null && countItem(self, resolved) >= count;
    }

    @SmeMember(on = SmeApi.PLAYER, value = "count", doc = "сколько таких предметов в инвентаре")
    public static long playerCount(FlowContext fc, ServerPlayer self, String item) {
        Item resolved = item(item);
        return resolved == null ? 0 : countItem(self, resolved);
    }

    @SmeMember(on = SmeApi.PLAYER, value = "take", doc = "забрать предметы; true, если хватило")
    public static boolean playerTake(FlowContext fc, ServerPlayer self, String item, int count) {
        Item resolved = item(item);
        if (resolved == null || count <= 0 || countItem(self, resolved) < count) return false;
        self.getInventory().clearOrCountMatchingItems(stack -> stack.is(resolved), count, self.inventoryMenu.getCraftSlots());
        self.containerMenu.broadcastChanges();
        self.inventoryMenu.slotsChanged(self.getInventory());
        return true;
    }

    @SmeMember(on = SmeApi.PLAYER, value = "give", doc = "выдать предметы")
    public static void playerGive(FlowContext fc, ServerPlayer self, String item, int count) {
        BuiltinStoryCommands.give(self, item, count);
    }

    @SmeMember(on = SmeApi.PLAYER, value = "message", doc = "сообщение в чат этому игроку")
    public static void playerMessage(FlowContext fc, ServerPlayer self, String text) {
        self.sendSystemMessage(Component.literal(text));
    }

    @SmeMember(on = SmeApi.PLAYER, value = "play_sound", doc = "проиграть звук у игрока")
    public static void playerPlaySound(FlowContext fc, ServerPlayer self, String sound) {
        BuiltinStoryCommands.playSound(self, sound);
    }

    @SmeMember(on = SmeApi.PLAYER, value = "add_xp", doc = "добавить очки опыта")
    public static void playerAddXp(FlowContext fc, ServerPlayer self, int amount) {
        self.giveExperiencePoints(amount);
    }

    @SmeMember(on = SmeApi.ENTITY, value = "name", property = true, doc = "отображаемое имя")
    public static String entityName(FlowContext fc, Entity self) {
        return self.getName().getString();
    }

    @SmeMember(on = SmeApi.ENTITY, value = "type", property = true, doc = "id типа сущности")
    public static String entityType(FlowContext fc, Entity self) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(self.getType());
        return key == null ? "" : key.toString();
    }

    @SmeMember(on = SmeApi.ENTITY, value = "pos", property = true, doc = "позиция")
    public static Vec3 entityPos(FlowContext fc, Entity self) {
        return self.position();
    }

    @SmeMember(on = SmeApi.ENTITY, value = "alive", property = true, doc = "жив ли")
    public static boolean entityAlive(FlowContext fc, Entity self) {
        return self.isAlive();
    }

    @SmeMember(on = SmeApi.ENTITY, value = "is_player", property = true, doc = "это игрок")
    public static boolean entityIsPlayer(FlowContext fc, Entity self) {
        return self instanceof ServerPlayer;
    }

    @SmeMember(on = SmeApi.ENTITY, value = "health", property = true, doc = "текущее здоровье")
    public static double entityHealth(FlowContext fc, Entity self) {
        return self instanceof LivingEntity living ? living.getHealth() : 0.0;
    }

    @SmeMember(on = SmeApi.ENTITY, value = "max_health", property = true, doc = "максимум здоровья")
    public static double entityMaxHealth(FlowContext fc, Entity self) {
        return self instanceof LivingEntity living ? living.getMaxHealth() : 0.0;
    }

    @SmeMember(on = SmeApi.ENTITY, value = "damage", doc = "нанести урон от имени игрока")
    public static void entityDamage(FlowContext fc, Entity self, double amount) {
        if (self == fc.player()) {
            self.hurt(self.damageSources().generic(), (float) amount);
        } else {
            self.hurt(fc.player().damageSources().playerAttack(fc.player()), (float) amount);
        }
    }

    @SmeMember(on = SmeApi.ENTITY, value = "heal", doc = "восстановить здоровье")
    public static void entityHeal(FlowContext fc, Entity self, double amount) {
        if (self instanceof LivingEntity living) living.heal((float) amount);
    }

    @SmeMember(on = SmeApi.ENTITY, value = "ignite", doc = "поджечь на seconds секунд")
    public static void entityIgnite(FlowContext fc, Entity self, int seconds) {
        self.setSecondsOnFire(seconds);
    }

    @SmeMember(on = SmeApi.ENTITY, value = "knockback", doc = "отбросить от игрока")
    public static void entityKnockback(FlowContext fc, Entity self, double strength) {
        if (!(self instanceof LivingEntity living)) return;
        Vec3 away = living.position().subtract(fc.player().position());
        living.knockback(strength, -away.x, -away.z);
    }

    @SmeMember(on = SmeApi.ENTITY, value = "effect", doc = "наложить эффект: id, секунды, уровень")
    public static void entityEffect(FlowContext fc, Entity self, String effect, int seconds, int level) {
        MobEffect resolved = effect(effect);
        if (resolved != null && self instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(resolved, seconds * 20, Math.max(0, level - 1)));
        }
    }

    @SmeMember(on = SmeApi.ENTITY, value = "teleport", doc = "переместить в точку")
    public static void entityTeleport(FlowContext fc, Entity self, Vec3 pos) {
        if (pos != null) self.teleportTo(pos.x, pos.y, pos.z);
    }

    @SmeMember(on = SmeApi.ENTITY, value = "distance_to", doc = "расстояние до сущности или точки")
    public static double entityDistanceTo(FlowContext fc, Entity self, Vec3 other) {
        return other == null ? Double.MAX_VALUE : self.position().distanceTo(other);
    }

    @SmeMember(on = SmeApi.NPC, value = "say", doc = "реплика NPC в чат игроку")
    public static void npcSay(FlowContext fc, NpcEntity self, String text) {
        fc.player().sendSystemMessage(Component.literal("<" + self.getName().getString() + "> " + text));
    }

    @SmeMember(on = SmeApi.NPC, value = "attack", doc = "напасть на сущность")
    public static void npcAttack(FlowContext fc, NpcEntity self, Entity target) {
        if (target instanceof LivingEntity living && living != self) {
            self.ensureAttackGoal();
            self.setTarget(living);
        }
    }

    @SmeMember(on = SmeApi.NPC, value = "calm", doc = "прекратить атаку")
    public static void npcCalm(FlowContext fc, NpcEntity self) {
        self.setTarget(null);
    }

    @SmeMember(on = SmeApi.NPC, value = "template", property = true, doc = "id шаблона")
    public static String npcTemplate(FlowContext fc, NpcEntity self) {
        return self.templateId() == null ? "" : self.templateId().toString();
    }

    @SmeMember(on = SmeApi.ITEM, value = "id", property = true, doc = "id предмета")
    public static String itemId(FlowContext fc, ItemEvents.Context self) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(self.stack().getItem());
        return key == null ? "" : key.toString();
    }

    @SmeMember(on = SmeApi.ITEM, value = "count", property = true, doc = "размер стопки")
    public static long itemCount(FlowContext fc, ItemEvents.Context self) {
        return self.stack().getCount();
    }

    @SmeMember(on = SmeApi.ITEM, value = "damage", doc = "потратить прочность")
    public static void itemDamage(FlowContext fc, ItemEvents.Context self, int amount) {
        ItemStack stack = self.stack();
        if (stack.isEmpty() || !stack.isDamageableItem()) return;
        EquipmentSlot slot = self.hand() == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND;
        stack.hurtAndBreak(amount, fc.player(), broken -> broken.broadcastBreakEvent(slot));
    }

    @SmeMember(on = SmeApi.ITEM, value = "consume", doc = "израсходовать count штук")
    public static void itemConsume(FlowContext fc, ItemEvents.Context self, int count) {
        if (!fc.player().getAbilities().instabuild) self.stack().shrink(count);
    }

    @SmeMember(on = SmeApi.ITEM, value = "cooldown", doc = "перезарядка в тиках (20 = 1 с)")
    public static void itemCooldown(FlowContext fc, ItemEvents.Context self, int ticks) {
        if (!self.stack().isEmpty()) fc.player().getCooldowns().addCooldown(self.stack().getItem(), ticks);
    }

    @SmeMember(on = SmeApi.POS, value = "x", property = true)
    public static double posX(FlowContext fc, Vec3 self) {
        return self.x;
    }

    @SmeMember(on = SmeApi.POS, value = "y", property = true)
    public static double posY(FlowContext fc, Vec3 self) {
        return self.y;
    }

    @SmeMember(on = SmeApi.POS, value = "z", property = true)
    public static double posZ(FlowContext fc, Vec3 self) {
        return self.z;
    }

    @SmeMember(on = SmeApi.POS, value = "offset", doc = "точка со смещением")
    public static Vec3 posOffset(FlowContext fc, Vec3 self, double dx, double dy, double dz) {
        return self.add(dx, dy, dz);
    }

    @SmeMember(on = SmeApi.WORLD, value = "time", property = true, doc = "время суток 0..23999")
    public static long worldTime(FlowContext fc, ServerLevel self) {
        return self.getDayTime() % 24000L;
    }

    @SmeMember(on = SmeApi.WORLD, value = "day", property = true, doc = "номер игрового дня")
    public static long worldDay(FlowContext fc, ServerLevel self) {
        return self.getDayTime() / 24000L;
    }

    @SmeMember(on = SmeApi.WORLD, value = "is_day", property = true)
    public static boolean worldIsDay(FlowContext fc, ServerLevel self) {
        long time = self.getDayTime() % 24000L;
        return time < 12300L || time > 23850L;
    }

    @SmeMember(on = SmeApi.WORLD, value = "raining", property = true)
    public static boolean worldRaining(FlowContext fc, ServerLevel self) {
        return self.isRaining();
    }

    @SmeMember(value = "npc", doc = "NPC по имени в скриптах")
    public static NpcEntity npc(FlowContext fc, String name) {
        return NpcLookup.resolve(fc.player().serverLevel(), name);
    }

    @SmeMember(value = "waypoint", doc = "позиция путевой точки")
    public static Vec3 waypoint(FlowContext fc, String name) {
        return ActorStoryCommands.waypoint(name);
    }

    @SmeMember(value = "pos", doc = "точка x y z")
    public static Vec3 pos(FlowContext fc, double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    @SmeMember(value = "random", doc = "целое от min до max включительно")
    public static long random(FlowContext fc, long min, long max) {
        if (max < min) return min;
        return min + (long) (fc.player().getRandom().nextDouble() * (max - min + 1));
    }

    @SmeMember(value = "chance", doc = "true с вероятностью percent из 100")
    public static boolean chance(FlowContext fc, double percent) {
        return fc.player().getRandom().nextDouble() * 100.0 < percent;
    }

    @SmeMember(value = "nearest", doc = "ближайшая к игроку сущность типа в радиусе")
    public static Entity nearest(FlowContext fc, String type, double radius) {
        ResourceLocation id = id(type);
        EntityType<?> resolved = id == null ? null : ForgeRegistries.ENTITY_TYPES.getValue(id);
        if (resolved == null) return null;
        UUID found = EntitySearch.findNearest(fc.player().serverLevel(), fc.player().position(), resolved, radius);
        return found == null ? null : fc.player().serverLevel().getEntity(found);
    }

    @SmeMember(value = "distance", doc = "расстояние между двумя сущностями или точками")
    public static double distance(FlowContext fc, Vec3 a, Vec3 b) {
        return a == null || b == null ? Double.MAX_VALUE : a.distanceTo(b);
    }

    @SmeMember(value = "quest_done", doc = "квест завершён")
    public static boolean questDone(FlowContext fc, String quest) {
        return QuestSystem.isCompleted(fc.player(), ScriptingRegistryFacade.storyId(quest));
    }

    @SmeMember(value = "quest_active", doc = "квест сейчас выполняется")
    public static boolean questActive(FlowContext fc, String quest) {
        return QuestSystem.isActive(fc.player(), ScriptingRegistryFacade.storyId(quest));
    }

    @SmeMember(value = "min")
    public static double min(FlowContext fc, double a, double b) {
        return Math.min(a, b);
    }

    @SmeMember(value = "max")
    public static double max(FlowContext fc, double a, double b) {
        return Math.max(a, b);
    }

    @SmeMember(value = "abs")
    public static double abs(FlowContext fc, double value) {
        return Math.abs(value);
    }

    @SmeMember(value = "floor")
    public static long floor(FlowContext fc, double value) {
        return (long) Math.floor(value);
    }

    @SmeMember(value = "round")
    public static long round(FlowContext fc, double value) {
        return Math.round(value);
    }

    public static List<String> contextTypes() {
        return List.of(SmeApi.PLAYER, SmeApi.NPC, SmeApi.ENTITY, SmeApi.ITEM, SmeApi.POS, SmeApi.WORLD);
    }
}

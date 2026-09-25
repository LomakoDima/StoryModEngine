package com.dimalab.storymodengine.common.world;

import com.dimalab.storymodengine.common.vfx.VfxWindSystem;
import com.dimalab.storymodengine.api.scripting.annotation.StoryCommand;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class WorldSettings {

    public static final int MAX_WEATHER_TICKS = 1_000_000;
    public static final double MAX_BORDER = 59_999_968.0;

    private record Rule(GameRules.Key<?> key, boolean bool, GameRules.Category category) {
    }

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    static {
        GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
            @Override
            public void visitBoolean(GameRules.Key<GameRules.BooleanValue> key, GameRules.Type<GameRules.BooleanValue> type) {
                RULES.put(key.getId(), new Rule(key, true, key.getCategory()));
            }

            @Override
            public void visitInteger(GameRules.Key<GameRules.IntegerValue> key, GameRules.Type<GameRules.IntegerValue> type) {
                RULES.put(key.getId(), new Rule(key, false, key.getCategory()));
            }
        });
    }

    private WorldSettings() {
    }

    public static CompoundTag snapshot(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        ServerLevel overworld = server.overworld();
        ServerLevelData data = server.getWorldData().overworldData();
        WorldSettingsData settings = WorldSettingsData.get(server);
        CompoundTag tag = new CompoundTag();
        long dayTime = overworld.getDayTime();
        tag.putLong("time", dayTime);
        tag.putLong("day", dayTime / 24000L + 1);
        tag.putDouble("timeSpeed", settings.timeSpeed());
        tag.putFloat("windAngle", settings.windAngle());
        tag.putFloat("windStrength", settings.windStrength());
        tag.putFloat("windGust", settings.windGust());
        String weather = data.isThundering() ? "thunder" : data.isRaining() ? "rain" : "clear";
        tag.putString("weather", weather);
        tag.putInt("weatherTime", switch (weather) {
            case "thunder" -> data.getThunderTime();
            case "rain" -> data.getRainTime();
            default -> data.getClearWeatherTime();
        });
        tag.putString("difficulty", server.getWorldData().getDifficulty().getKey());
        tag.putBoolean("difficultyLocked", server.getWorldData().isDifficultyLocked());
        tag.putBoolean("hardcore", server.getWorldData().isHardcore());
        tag.putString("defaultGameMode", server.getDefaultGameType().getName());
        tag.putString("gameMode", player.gameMode.getGameModeForPlayer().getName());
        tag.putInt("spawnX", data.getXSpawn());
        tag.putInt("spawnY", data.getYSpawn());
        tag.putInt("spawnZ", data.getZSpawn());
        tag.putFloat("spawnAngle", data.getSpawnAngle());
        WorldBorder border = player.serverLevel().getWorldBorder();
        tag.putDouble("borderX", border.getCenterX());
        tag.putDouble("borderZ", border.getCenterZ());
        tag.putDouble("borderSize", border.getSize());
        GameRules rules = server.getGameRules();
        GameRules defaults = new GameRules();
        ListTag ruleList = new ListTag();
        for (Map.Entry<String, Rule> entry : RULES.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putString("key", entry.getKey());
            item.putString("category", entry.getValue().category().name());
            item.putString("categoryName", entry.getValue().category().getDescriptionId());
            item.putBoolean("bool", entry.getValue().bool());
            item.putString("value", rules.getRule(entry.getValue().key()).serialize());
            item.putString("default", defaults.getRule(entry.getValue().key()).serialize());
            ruleList.add(item);
        }
        tag.put("rules", ruleList);
        ListTag presets = new ListTag();
        for (String name : settings.presets().keySet()) {
            presets.add(StringTag.valueOf(name));
        }
        tag.put("presets", presets);
        CompoundTag info = new CompoundTag();
        info.putString("level", server.getWorldData().getLevelName());
        info.putLong("seed", server.getWorldData().worldGenOptions().seed());
        info.putString("dimension", player.serverLevel().dimension().location().toString());
        int hostile = 0;
        int animals = 0;
        int items = 0;
        int entities = 0;
        for (Entity entity : player.serverLevel().getAllEntities()) {
            entities++;
            if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) {
                items++;
            } else if (entity instanceof Mob && !(entity instanceof NpcEntity)) {
                if (entity instanceof Enemy) hostile++;
                else animals++;
            }
        }
        info.putInt("entities", entities);
        info.putInt("hostile", hostile);
        info.putInt("animals", animals);
        info.putInt("items", items);
        info.putInt("players", server.getPlayerCount());
        tag.put("info", info);
        return tag;
    }

    public static void apply(ServerPlayer player, CompoundTag changes) {
        MinecraftServer server = player.getServer();
        ServerLevel overworld = server.overworld();
        WorldSettingsData settings = WorldSettingsData.get(server);
        if (changes.contains("time")) {
            long time = changes.getLong("time");
            for (ServerLevel level : server.getAllLevels()) {
                level.setDayTime(time);
            }
        }
        if (changes.contains("timeSpeed")) {
            settings.setTimeSpeed(changes.getDouble("timeSpeed"));
        }
        if (changes.contains("windStrength") || changes.contains("windAngle") || changes.contains("windGust")) {
            float angle = changes.contains("windAngle") ? changes.getFloat("windAngle") : settings.windAngle();
            float strength = changes.contains("windStrength") ? changes.getFloat("windStrength") : settings.windStrength();
            float gust = changes.contains("windGust") ? changes.getFloat("windGust") : settings.windGust();
            VfxWindSystem.set(server, angle, strength, gust);
        }
        if (changes.contains("weather")) {
            applyWeather(overworld, changes.getString("weather"), changes.getInt("weatherTime"));
        }
        if (changes.contains("difficulty")) {
            Difficulty difficulty = Difficulty.byName(changes.getString("difficulty"));
            if (difficulty != null) {
                server.setDifficulty(difficulty, true);
            }
        }
        if (changes.contains("difficultyLocked")) {
            server.setDifficultyLocked(changes.getBoolean("difficultyLocked"));
        }
        if (changes.contains("defaultGameMode")) {
            GameType type = GameType.byName(changes.getString("defaultGameMode"), null);
            if (type != null) {
                server.setDefaultGameType(type);
            }
        }
        if (changes.contains("gameMode")) {
            GameType type = GameType.byName(changes.getString("gameMode"), null);
            if (type != null) {
                player.setGameMode(type);
            }
        }
        if (changes.contains("spawnX")) {
            BlockPos pos = new BlockPos(changes.getInt("spawnX"), Mth.clamp(changes.getInt("spawnY"), -2048, 4096), changes.getInt("spawnZ"));
            overworld.setDefaultSpawnPos(pos, changes.getFloat("spawnAngle"));
        }
        if (changes.contains("borderSize") || changes.contains("borderX")) {
            WorldBorder border = player.serverLevel().getWorldBorder();
            if (changes.contains("borderX")) {
                double x = Mth.clamp(changes.getDouble("borderX"), -29_999_984.0, 29_999_984.0);
                double z = Mth.clamp(changes.getDouble("borderZ"), -29_999_984.0, 29_999_984.0);
                border.setCenter(x, z);
            }
            if (changes.contains("borderSize")) {
                double size = changes.getDouble("borderSize");
                if (Double.isFinite(size)) {
                    border.setSize(Mth.clamp(size, 1.0, MAX_BORDER));
                }
            }
        }
        if (changes.contains("rules")) {
            CompoundTag rules = changes.getCompound("rules");
            for (String key : rules.getAllKeys()) {
                setRule(server, key, rules.getString(key));
            }
        }
    }

    private static void applyWeather(ServerLevel level, String weather, int ticks) {
        int duration = ticks > 0 ? Mth.clamp(ticks, 20, MAX_WEATHER_TICKS) : 12_000 + level.random.nextInt(168_000);
        switch (weather) {
            case "clear" -> level.setWeatherParameters(duration, 0, false, false);
            case "rain" -> level.setWeatherParameters(0, duration, true, false);
            case "thunder" -> level.setWeatherParameters(0, duration, true, true);
            default -> EngineLog.channel("World").warn("Unknown weather '{}'", weather);
        }
    }

    @SuppressWarnings("unchecked")
    public static boolean setRule(MinecraftServer server, String key, String value) {
        Rule rule = RULES.get(key);
        if (rule == null) {
            EngineLog.channel("World").warn("Unknown game rule '{}'", key);
            return false;
        }
        if (rule.bool()) {
            GameRules.BooleanValue target = server.getGameRules().getRule((GameRules.Key<GameRules.BooleanValue>) rule.key());
            target.set(Boolean.parseBoolean(value.trim()), server);
            return true;
        }
        try {
            int number = Integer.parseInt(value.trim());
            GameRules.IntegerValue target = server.getGameRules().getRule((GameRules.Key<GameRules.IntegerValue>) rule.key());
            target.set(number, server);
            return true;
        } catch (NumberFormatException e) {
            EngineLog.channel("World").warn("Game rule '{}' needs a whole number, got '{}'", key, value);
            return false;
        }
    }

    public static int cleanup(ServerPlayer player, String what) {
        List<Entity> doomed = new ArrayList<>();
        for (Entity entity : player.serverLevel().getAllEntities()) {
            boolean match = switch (what) {
                case "items" -> entity instanceof ItemEntity || entity instanceof ExperienceOrb;
                case "hostile" -> entity instanceof Enemy && entity instanceof Mob mob && !mob.hasCustomName() && !mob.isPersistenceRequired() && !(entity instanceof NpcEntity);
                case "animals" -> entity instanceof Mob mob && !(entity instanceof Enemy) && !mob.hasCustomName() && !(entity instanceof NpcEntity);
                default -> false;
            };
            if (match) {
                doomed.add(entity);
            }
        }
        for (Entity entity : doomed) {
            entity.discard();
        }
        return doomed.size();
    }

    public static CompoundTag sanitizePreset(CompoundTag source) {
        CompoundTag clean = new CompoundTag();
        for (String key : List.of("time", "timeSpeed", "weather", "weatherTime", "difficulty", "windAngle", "windStrength", "windGust")) {
            if (source.contains(key)) {
                clean.put(key, source.get(key).copy());
            }
        }
        if (source.contains("rules")) {
            CompoundTag rules = new CompoundTag();
            CompoundTag given = source.getCompound("rules");
            for (String key : given.getAllKeys()) {
                if (RULES.containsKey(key)) {
                    rules.putString(key, given.getString(key));
                }
            }
            clean.put("rules", rules);
        }
        return clean;
    }

    public static boolean applyPreset(ServerPlayer player, String name) {
        CompoundTag preset = WorldSettingsData.get(player.getServer()).presets().get(name);
        if (preset == null) {
            return false;
        }
        apply(player, sanitizePreset(preset));
        return true;
    }

    @StoryCommand("world_preset")
    public static void worldPreset(ServerPlayer player, String name) {
        if (!applyPreset(player, name)) {
            EngineLog.channel("World").warn("world_preset: no preset named '{}'", name);
        }
    }

    @StoryCommand("world_time_speed")
    public static void worldTimeSpeed(ServerPlayer player, double speed) {
        WorldSettingsData.get(player.getServer()).setTimeSpeed(speed);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        WorldSettingsData settings = WorldSettingsData.get(server);
        if (settings.timeSpeed() == 1.0 || !server.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
            return;
        }
        long extra = settings.consumeExtraTicks();
        if (extra == 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            level.setDayTime(level.getDayTime() + extra);
        }
    }
}

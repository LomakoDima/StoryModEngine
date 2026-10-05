package com.dimalab.storymodengine.client.cinematic;

import com.dimalab.storymodengine.client.postfx.PostFxPlayer;
import com.dimalab.storymodengine.client.video.CutsceneVideo;
import com.dimalab.storymodengine.common.cinematic.Timeline;
import com.dimalab.storymodengine.common.cinematic.track.EnvironmentTrack;
import com.dimalab.storymodengine.common.cinematic.track.PostFxTrack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.GameRules;

import java.util.HashMap;
import java.util.Map;

public final class CutsceneClipApplier {

    private static final float WEATHER_STEP = 0.05f;
    private static final float TICKS_PER_SECOND = 20f;

    private static final Map<PostFxTrack.Clip, Integer> POST_FX = new HashMap<>();

    private static boolean environmentActive;
    private static boolean timeOverridden;
    private static boolean weatherOverridden;
    private static long savedDayTime;
    private static long savedGameTime;
    private static float savedRain;
    private static float savedThunder;
    private static float rain;
    private static float thunder;

    private CutsceneClipApplier() {
    }

    public static void apply(Timeline timeline, int tick, float partialTick, boolean instantWeather) {
        applyEnvironment(timeline.environment(), tick, partialTick, instantWeather);
        applyPostFx(timeline.postFx(), tick);
    }

    public static void applyTime(EnvironmentTrack track, int tick, float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || track == null || !environmentActive || !track.hasTime()) {
            return;
        }
        level.setDayTime(track.timeAt(tick, partialTick));
    }

    public static void applyEnvironment(EnvironmentTrack track, int tick, float partialTick, boolean instantWeather) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || track == null || track.isEmpty()) {
            return;
        }
        if (!environmentActive) {
            environmentActive = true;
            savedDayTime = level.getDayTime();
            savedGameTime = level.getGameTime();
            savedRain = level.getRainLevel(1f);
            savedThunder = level.getThunderLevel(1f);
            rain = savedRain;
            thunder = savedThunder;
        }
        if (track.hasTime()) {
            timeOverridden = true;
            level.setDayTime(track.timeAt(tick, partialTick));
        }
        if (track.hasWeather()) {
            weatherOverridden = true;
            int weather = track.weatherAt(tick, partialTick);
            float targetRain = weather >= EnvironmentTrack.RAIN ? 1f : 0f;
            float targetThunder = weather == EnvironmentTrack.THUNDER ? 1f : 0f;
            rain = instantWeather ? targetRain : approach(rain, targetRain);
            thunder = instantWeather ? targetThunder : approach(thunder, targetThunder);
            level.setRainLevel(rain);
            level.setThunderLevel(thunder);
        }
    }

    public static void applyPostFx(PostFxTrack track, int tick) {
        if (track == null) {
            return;
        }
        for (PostFxTrack.Clip clip : track.clips()) {
            boolean active = clip.isActiveAt(tick);
            Integer handle = POST_FX.get(clip);
            if (active && handle == null) {
                float remaining = (clip.endTick() - tick) / TICKS_PER_SECOND;
                POST_FX.put(clip, PostFxPlayer.INSTANCE.play(clip.preset(), remaining, clip.strength()));
            } else if (!active && handle != null) {
                PostFxPlayer.INSTANCE.stop(handle);
                POST_FX.remove(clip);
            }
        }
        POST_FX.keySet().removeIf(clip -> {
            if (track.clips().contains(clip)) {
                return false;
            }
            PostFxPlayer.INSTANCE.stop(POST_FX.get(clip));
            return true;
        });
    }

    public static void clearPostFx() {
        for (Integer handle : POST_FX.values()) {
            PostFxPlayer.INSTANCE.stop(handle);
        }
        POST_FX.clear();
    }

    public static void restore() {
        clearPostFx();
        CutsceneVideo.clear();
        com.dimalab.storymodengine.client.replay.CutsceneTakes.clear();
        com.dimalab.storymodengine.client.replay.CutsceneCast.clear();
        if (!environmentActive) {
            return;
        }
        environmentActive = false;
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            if (timeOverridden) {
                boolean cycle = level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
                level.setDayTime(cycle ? savedDayTime + (level.getGameTime() - savedGameTime) : savedDayTime);
            }
            if (weatherOverridden) {
                level.setRainLevel(savedRain);
                level.setThunderLevel(savedThunder);
            }
        }
        timeOverridden = false;
        weatherOverridden = false;
    }

    private static float approach(float current, float target) {
        if (Math.abs(target - current) <= WEATHER_STEP) {
            return target;
        }
        return current + Math.signum(target - current) * WEATHER_STEP;
    }
}

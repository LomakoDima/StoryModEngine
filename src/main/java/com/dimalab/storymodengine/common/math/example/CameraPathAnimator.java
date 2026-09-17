package com.dimalab.storymodengine.common.math.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.api.math.Numbers;
import com.dimalab.storymodengine.api.math.curve.ArcLengthTable;
import com.dimalab.storymodengine.api.math.curve.CatmullRomSpline;
import com.dimalab.storymodengine.api.math.curve.Curve;
import com.dimalab.storymodengine.api.math.interp.Easing;
import com.dimalab.storymodengine.api.math.transform.Transform;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = StoryModEngine.MODID)
public final class CameraPathAnimator {

    private static final Map<UUID, Animation> ACTIVE = new HashMap<>();

    private CameraPathAnimator() {
    }

    public static void start(ServerPlayer player, CatmullRomSpline<Transform> path, int durationTicks, Easing easing) {
        Curve<Vector3f> positionCurve = t -> path.sample(t).translation();
        ArcLengthTable arcLength = ArcLengthTable.build(positionCurve, 64);
        ACTIVE.put(player.getUUID(), new Animation(player, path, arcLength, easing, durationTicks));
    }

    public static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) {
            return;
        }

        Iterator<Animation> it = ACTIVE.values().iterator();
        while (it.hasNext()) {
            Animation animation = it.next();
            animation.elapsedTicks++;

            float rawProgress = Numbers.saturate((float) animation.elapsedTicks / animation.durationTicks);
            float easedProgress = animation.easing.apply(rawProgress);
            float t = animation.arcLength.parameterAtFraction(easedProgress);
            Transform pose = animation.path.sample(t);

            float[] yawPitch = Angles.toYawPitch(pose.rotation());
            Vector3f pos = pose.translation();
            animation.player.teleportTo(animation.player.serverLevel(), pos.x, pos.y, pos.z, yawPitch[0], yawPitch[1]);

            if (rawProgress >= 1f) {
                animation.player.sendSystemMessage(Component.literal("[StoryModEngine] Camera path finished."));
                it.remove();
            }
        }
    }

    private static final class Animation {
        final ServerPlayer player;
        final CatmullRomSpline<Transform> path;
        final ArcLengthTable arcLength;
        final Easing easing;
        final int durationTicks;
        int elapsedTicks;

        Animation(ServerPlayer player, CatmullRomSpline<Transform> path, ArcLengthTable arcLength, Easing easing, int durationTicks) {
            this.player = player;
            this.path = path;
            this.arcLength = arcLength;
            this.easing = easing;
            this.durationTicks = durationTicks;
        }
    }
}

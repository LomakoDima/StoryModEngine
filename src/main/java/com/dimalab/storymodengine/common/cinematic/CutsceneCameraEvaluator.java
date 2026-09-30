package com.dimalab.storymodengine.common.cinematic;

import com.dimalab.storymodengine.api.math.Angles;
import com.dimalab.storymodengine.api.math.interp.Interpolators;
import com.dimalab.storymodengine.common.cinematic.binding.LookAt;
import com.dimalab.storymodengine.common.cinematic.state.CameraState;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class CutsceneCameraEvaluator {

    private CutsceneCameraEvaluator() {
    }

    public static CameraState evaluate(Timeline timeline, CutsceneContext context, int tick, float partialTick) {
        Shot shot = timeline.activeShot(tick);
        if (shot == null) {
            return null;
        }
        CameraState state = context.frame().apply(shot.camera().evaluate(tick, partialTick));
        int sinceStart = tick - shot.startTick();
        if (shot.transition() == Shot.Transition.CROSSFADE && shot.transitionTicks() > 0 && sinceStart < shot.transitionTicks()) {
            Shot previous = previousShot(timeline, shot);
            if (previous != null) {
                CameraState from = context.frame().apply(previous.camera().evaluate(tick, partialTick));
                float t = Mth.clamp((sinceStart + partialTick + 1f) / shot.transitionTicks(), 0f, 1f);
                state = blend(from, state, t);
            }
        }
        LookAt lookAt = shot.camera().lookAt();
        if (lookAt != null) {
            Vector3f target = lookAt.resolve(context);
            if (target != null) {
                state = new CameraState(state.position(), Angles.lookAt(state.position(), target), state.fov(), state.roll());
            }
        }
        return state;
    }

    public static float transitionFade(Timeline timeline, int tick, float partialTick) {
        Shot shot = timeline.activeShot(tick);
        if (shot == null || shot.transition() != Shot.Transition.FADE || shot.transitionTicks() <= 0) {
            return 0f;
        }
        int sinceStart = tick - shot.startTick();
        if (sinceStart >= shot.transitionTicks() || previousShot(timeline, shot) == null) {
            return 0f;
        }
        float half = shot.transitionTicks() / 2f;
        return Mth.clamp(1f - Math.abs((sinceStart + partialTick + 1f) - half) / half, 0f, 1f);
    }

    private static Shot previousShot(Timeline timeline, Shot shot) {
        if (shot.startTick() <= 0) {
            return null;
        }
        Shot previous = timeline.activeShot(shot.startTick() - 1);
        return previous == shot ? null : previous;
    }

    private static CameraState blend(CameraState a, CameraState b, float t) {
        return new CameraState(
                Interpolators.VECTOR3F.interpolate(a.position(), b.position(), t),
                Interpolators.QUATERNION_SLERP.interpolate(a.rotation(), b.rotation(), t),
                Interpolators.FLOAT.interpolate(a.fov(), b.fov(), t),
                Interpolators.FLOAT.interpolate(a.roll(), b.roll(), t));
    }
}

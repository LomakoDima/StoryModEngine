package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.common.model.rig.HumanoidBones;
import net.minecraft.util.Mth;

import java.util.Map;

public final class HumanoidPoser {

    private static final float AXIS_FLIP = -1.0F;

    private HumanoidPoser() {
    }

    public static void pose(ModelInstance instance, float limbSwing, float limbSwingAmount,
                            float ageInTicks, float netHeadYaw, float headPitch, float attackProgress) {
        Map<String, RuntimeNode> bones = instance.nodesByName();

        RuntimeNode head = bones.get(HumanoidBones.HEAD);
        if (head != null) {
            head.rotation()
                    .rotateY(AXIS_FLIP * netHeadYaw * Mth.DEG_TO_RAD)
                    .rotateX(AXIS_FLIP * headPitch * Mth.DEG_TO_RAD);
        }

        float stride = Mth.cos(limbSwing * 0.6662f) * 1.4f * limbSwingAmount;
        applyPitch(bones.get(HumanoidBones.RIGHT_ARM), -stride * 0.5f);
        applyPitch(bones.get(HumanoidBones.LEFT_ARM), stride * 0.5f);
        applyPitch(bones.get(HumanoidBones.RIGHT_LEG), stride);
        applyPitch(bones.get(HumanoidBones.LEFT_LEG), -stride);

        float idle = Mth.cos(ageInTicks * 0.09f) * 0.05f * (1f - limbSwingAmount);
        applyRoll(bones.get(HumanoidBones.RIGHT_ARM), -idle);
        applyRoll(bones.get(HumanoidBones.LEFT_ARM), idle);

        if (attackProgress > 0f) {
            float swing = Mth.sin(Mth.sqrt(attackProgress) * Mth.PI);
            applyPitch(bones.get(HumanoidBones.RIGHT_ARM), -swing * 2.2f);
            RuntimeNode body = bones.get(HumanoidBones.BODY);
            if (body != null) {
                body.rotation().rotateY(AXIS_FLIP * swing * 0.2f);
            }
        }
    }

    private static void applyPitch(RuntimeNode bone, float radians) {
        if (bone != null) {
            bone.rotation().rotateX(AXIS_FLIP * radians);
        }
    }

    private static void applyRoll(RuntimeNode bone, float radians) {
        if (bone != null) {
            bone.rotation().rotateZ(radians);
        }
    }
}

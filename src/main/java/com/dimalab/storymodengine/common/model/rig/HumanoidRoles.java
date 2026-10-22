package com.dimalab.storymodengine.common.model.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.joml.Vector3f;

public record HumanoidRoles(String profile, String pelvis, String spine, String chest, String head,
                            Limb leftLeg, Limb rightLeg, Limb leftArm, Limb rightArm) {

    public record Limb(String upper, String lower, Vector3f effector, String effectorNode) {

        static Limb parse(JsonObject json) {
            if (json == null) {
                return null;
            }
            Vector3f effector = new Vector3f();
            if (json.has("effector") && json.get("effector").isJsonArray()) {
                JsonArray array = json.getAsJsonArray("effector");
                effector.set(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
            }
            String effectorNode = json.has("effectorNode") ? json.get("effectorNode").getAsString() : null;
            return new Limb(string(json, "upper"), string(json, "lower"), effector, effectorNode);
        }
    }

    public static HumanoidRoles parse(JsonObject json) {
        return new HumanoidRoles(
                string(json, "profile"),
                string(json, "pelvis"),
                string(json, "spine"),
                string(json, "chest"),
                string(json, "head"),
                Limb.parse(object(json, "leftLeg")),
                Limb.parse(object(json, "rightLeg")),
                Limb.parse(object(json, "leftArm")),
                Limb.parse(object(json, "rightArm")));
    }

    public boolean hasLegs() {
        return leftLeg != null && rightLeg != null && pelvis != null;
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : null;
    }

    private static JsonObject object(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonObject() ? json.getAsJsonObject(key) : null;
    }
}

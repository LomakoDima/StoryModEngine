package com.dimalab.storymodengine.common.model;

import java.util.Map;

public record AnimationEventDef(float time, String vfx, String bone, boolean follow, float duration,
                                float offsetX, float offsetY, float offsetZ,
                                Map<String, Double> params, String sound, float volume, float pitch) {
}

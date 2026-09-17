package com.dimalab.storymodengine.client.model.animator;

import java.util.Set;

public record BoneMask(Set<String> includes, Set<String> excludes) {

    public static final BoneMask FULL = new BoneMask(Set.of(), Set.of());

    public BoneMask {
        includes = Set.copyOf(includes);
        excludes = Set.copyOf(excludes);
    }

    public static BoneMask of(String... bones) {
        java.util.LinkedHashSet<String> includeSet = new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<String> excludeSet = new java.util.LinkedHashSet<>();
        for (String bone : bones) {
            if (bone.startsWith("!")) {
                excludeSet.add(bone.substring(1));
            } else {
                includeSet.add(bone);
            }
        }
        return new BoneMask(includeSet, excludeSet);
    }
}

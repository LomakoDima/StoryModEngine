package com.dimalab.storymodengine.common.container;

public record ContainerDefinition(String name, String title, int rows, boolean perPlayer) {

    public int size() {
        return rows * 9;
    }
}

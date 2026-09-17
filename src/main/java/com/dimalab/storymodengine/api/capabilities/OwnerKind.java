package com.dimalab.storymodengine.api.capabilities;

public enum OwnerKind {
    ENTITY,
    BLOCK_ENTITY,
    LEVEL;

    public static OwnerKind of(Class<?> dataType) {
        boolean entity = EntityCapability.class.isAssignableFrom(dataType);
        boolean blockEntity = BlockEntityCapability.class.isAssignableFrom(dataType);
        boolean level = LevelCapability.class.isAssignableFrom(dataType);
        int matches = (entity ? 1 : 0) + (blockEntity ? 1 : 0) + (level ? 1 : 0);
        if (matches != 1) {
            return null;
        }
        if (entity) return ENTITY;
        if (blockEntity) return BLOCK_ENTITY;
        return LEVEL;
    }
}

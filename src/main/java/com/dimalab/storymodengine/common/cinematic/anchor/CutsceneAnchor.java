package com.dimalab.storymodengine.common.cinematic.anchor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public record CutsceneAnchor(Kind kind, float x, float y, float z, float yaw, int entityId, boolean rotate, boolean follow) {

    public enum Kind {
        RECORDED,
        PLAYER,
        ENTITY,
        BLOCK
    }

    public static final CutsceneAnchor RECORDED = new CutsceneAnchor(Kind.RECORDED, 0f, 0f, 0f, 0f, -1, true, false);

    public static CutsceneAnchor player(boolean rotate, boolean follow) {
        return new CutsceneAnchor(Kind.PLAYER, 0f, 0f, 0f, 0f, -1, rotate, follow);
    }

    public static CutsceneAnchor entity(int entityId, boolean rotate, boolean follow) {
        return new CutsceneAnchor(Kind.ENTITY, 0f, 0f, 0f, 0f, entityId, rotate, follow);
    }

    public static CutsceneAnchor position(float x, float y, float z, float yaw, boolean rotate) {
        return new CutsceneAnchor(Kind.BLOCK, x, y, z, yaw, -1, rotate, false);
    }

    public boolean follows() {
        return follow && (kind == Kind.PLAYER || kind == Kind.ENTITY);
    }

    public CutsceneFrame resolve(CutsceneOrigin origin, Level level, Player viewer) {
        CutsceneOrigin base = origin == null ? CutsceneOrigin.IDENTITY : origin;
        return switch (kind) {
            case RECORDED -> base.frame();
            case BLOCK -> new CutsceneFrame(x, y, z, rotate ? yaw : base.yaw());
            case PLAYER -> viewer == null ? base.frame() : around(viewer, base);
            case ENTITY -> {
                Entity entity = level == null || entityId < 0 ? null : level.getEntity(entityId);
                yield entity == null ? base.frame() : around(entity, base);
            }
        };
    }

    private CutsceneFrame around(Entity entity, CutsceneOrigin base) {
        return new CutsceneFrame((float) entity.getX(), (float) entity.getY(), (float) entity.getZ(),
                rotate ? entity.getYRot() : base.yaw());
    }
}

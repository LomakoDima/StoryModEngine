package com.dimalab.storymodengine.common.movement;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MantleGeometry {

    public static final int LOW = 1;
    public static final int HIGH = 2;
    public static final int VAULT = 3;

    public static final float MIN_HEIGHT = 0.6f;
    public static final float LOW_LIMIT = 1.25f;
    public static final float VAULT_LIMIT = 1.1f;

    private static final double REACH = 0.4;
    private static final double VAULT_LANDING = 2.0;
    private static final double LEDGE_LIFT = 0.02;
    private static final double VAULT_LIFT = 0.05;
    private static final double SAMPLE_STEP = 0.15;
    private static final double MAX_TRAVEL = 2.6;
    private static final int VAULT_TICKS = 11;
    private static final float CLIMB_BASE_TICKS = 6f;
    private static final float CLIMB_TICKS_PER_BLOCK = 6.5f;

    public record Plan(int type, Vec3 start, double top, Vec3 target, Vec3 edge, float yaw) {

        public int ticks() {
            return ticksFor(type, (float) (top - start.y));
        }
    }

    private MantleGeometry() {
    }

    public static int ticksFor(int type, float height) {
        if (type == VAULT) {
            return VAULT_TICKS;
        }
        return Math.max(10, Math.round(CLIMB_BASE_TICKS + CLIMB_TICKS_PER_BLOCK * height));
    }

    public static float timing(int type, float progress) {
        float p = Math.max(0f, Math.min(1f, progress));
        if (type == VAULT) {
            return p;
        }
        return p < 0.5f ? 4f * p * p * p : 1f - (float) Math.pow(-2f * p + 2f, 3) / 2f;
    }

    public static Vec3 forward(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0.0, Math.cos(radians));
    }

    public static Plan find(Player player, LocomotionRules rules) {
        if (!rules.mantleEnabled()) {
            return null;
        }
        Level level = player.level();
        float yaw = player.getYRot();
        Vec3 dir = forward(yaw);
        Vec3 start = player.position();
        AABB box = player.getBoundingBox();
        double half = box.getXsize() / 2.0;
        if (level.noCollision(player, box.move(dir.scale(REACH - 0.05)))) {
            return null;
        }
        double ceiling = start.y + rules.maxMantleHeight() + 0.05;
        Vec3 front = start.add(dir.scale(half + REACH));
        BlockHitResult hit = level.clip(new ClipContext(new Vec3(front.x, ceiling + 0.01, front.z),
                new Vec3(front.x, start.y + MIN_HEIGHT - 0.05, front.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        double top = hit.getLocation().y;
        if (top >= ceiling) {
            return null;
        }
        double height = top - start.y;
        if (height < MIN_HEIGHT || height > rules.maxMantleHeight() + 1e-3) {
            return null;
        }
        Vec3 edge = edge(player, start, top, dir, half);

        if (rules.vaultEnabled() && player.isSprinting() && height <= VAULT_LIMIT) {
            Plan vault = vault(player, start, top, dir, edge, yaw);
            if (vault != null) {
                return vault;
            }
        }
        Vec3 target = new Vec3(start.x + dir.x * (half * 2 + REACH), top, start.z + dir.z * (half * 2 + REACH));
        Plan plan = new Plan(height <= LOW_LIMIT ? LOW : HIGH, start, top, target, edge, yaw);
        return pathClear(player, plan) && supported(player, target) ? plan : null;
    }

    public static boolean validate(Player player, Plan plan, LocomotionRules rules) {
        if (plan.type() < LOW || plan.type() > VAULT || !rules.mantleEnabled()) {
            return false;
        }
        if (plan.type() == VAULT && !rules.vaultEnabled()) {
            return false;
        }
        if (player.isSpectator() || player.isPassenger() || player.isFallFlying() || player.isSwimming()
                || player.isSleeping() || player.getAbilities().flying) {
            return false;
        }
        if (plan.start().distanceTo(player.position()) > 1.5) {
            return false;
        }
        double height = plan.top() - plan.start().y;
        if (height < MIN_HEIGHT - 0.05 || height > rules.maxMantleHeight() + 0.05) {
            return false;
        }
        if (plan.type() == VAULT && height > VAULT_LIMIT + 0.05) {
            return false;
        }
        double dx = plan.target().x - plan.start().x;
        double dz = plan.target().z - plan.start().z;
        if (Math.sqrt(dx * dx + dz * dz) > MAX_TRAVEL) {
            return false;
        }
        return pathClear(player, plan) && (plan.type() == VAULT || supported(player, plan.target()));
    }

    public static Vec3 at(Plan plan, float progress) {
        Vec3[] points = points(plan);
        float[] marks = marks(plan.type());
        float t = timing(plan.type(), progress);
        for (int i = 0; i < points.length - 1; i++) {
            if (t <= marks[i + 1]) {
                float span = marks[i + 1] - marks[i];
                float local = span <= 0f ? 1f : (t - marks[i]) / span;
                return points[i].lerp(points[i + 1], local);
            }
        }
        return points[points.length - 1];
    }

    public static Vec3[] points(Plan plan) {
        Vec3 start = plan.start();
        Vec3 target = plan.target();
        if (plan.type() == VAULT) {
            double lift = plan.top() + VAULT_LIFT;
            return new Vec3[]{start, new Vec3(start.x, lift, start.z), new Vec3(target.x, lift, target.z), target};
        }
        double lift = plan.top() + LEDGE_LIFT;
        return new Vec3[]{start, new Vec3(start.x, lift, start.z), new Vec3(target.x, lift, target.z)};
    }

    private static float[] marks(int type) {
        return switch (type) {
            case HIGH -> new float[]{0f, 0.6f, 1f};
            case VAULT -> new float[]{0f, 0.3f, 0.75f, 1f};
            default -> new float[]{0f, 0.55f, 1f};
        };
    }

    private static Plan vault(Player player, Vec3 start, double top, Vec3 dir, Vec3 edge, float yaw) {
        Level level = player.level();
        Vec3 landing = start.add(dir.scale(VAULT_LANDING));
        BlockHitResult ground = level.clip(new ClipContext(new Vec3(landing.x, top + VAULT_LIFT, landing.z),
                new Vec3(landing.x, start.y - 1.0, landing.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ground.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        double landingY = ground.getLocation().y;
        if (landingY > start.y + 0.1 || landingY >= top - 0.01) {
            return null;
        }
        Plan plan = new Plan(VAULT, start, top, new Vec3(landing.x, landingY, landing.z), edge, yaw);
        return pathClear(player, plan) ? plan : null;
    }

    private static Vec3 edge(Player player, Vec3 start, double top, Vec3 dir, double half) {
        Vec3 from = new Vec3(start.x, top - 0.05, start.z);
        BlockHitResult face = player.level().clip(new ClipContext(from, from.add(dir.scale(half + REACH + 0.3)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (face.getType() == HitResult.Type.BLOCK) {
            return new Vec3(face.getLocation().x, top, face.getLocation().z);
        }
        return new Vec3(start.x + dir.x * (half + 0.02), top, start.z + dir.z * (half + 0.02));
    }

    private static boolean pathClear(Player player, Plan plan) {
        EntityDimensions dimensions = player.getDimensions(Pose.STANDING);
        Vec3[] points = points(plan);
        for (int i = 0; i < points.length - 1; i++) {
            Vec3 from = points[i];
            Vec3 to = points[i + 1];
            int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / SAMPLE_STEP));
            for (int s = i == 0 ? 1 : 0; s <= steps; s++) {
                Vec3 point = from.lerp(to, s / (double) steps);
                if (!player.level().noCollision(player, dimensions.makeBoundingBox(point).deflate(1e-3))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean supported(Player player, Vec3 target) {
        AABB below = player.getDimensions(Pose.STANDING).makeBoundingBox(target).move(0.0, -0.1, 0.0);
        return !player.level().noCollision(player, below);
    }
}

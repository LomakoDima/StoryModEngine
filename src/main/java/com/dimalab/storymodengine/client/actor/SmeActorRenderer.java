package com.dimalab.storymodengine.client.actor;

import com.dimalab.storymodengine.client.editor.EditorSceneState;
import com.dimalab.storymodengine.client.editor.EditorSelection;
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport;
import com.dimalab.storymodengine.client.ui.UiIconRegion;
import com.dimalab.storymodengine.client.vfx.ActorVfx;
import com.dimalab.storymodengine.client.vfx.EffectHandle;
import com.dimalab.storymodengine.client.ui.UiIcons;
import com.dimalab.storymodengine.common.actor.ActorKind;
import com.dimalab.storymodengine.common.actor.SmeActorEntity;
import com.dimalab.storymodengine.common.scripting.registry.ZoneRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public class SmeActorRenderer extends EntityRenderer<SmeActorEntity> {

    private static final ResourceLocation ATLAS = new ResourceLocation("storymodengine", "textures/gui/editor_icons_world.png");
    private static final float ICON_SIZE = 0.5f;
    private static final int CIRCLE_SEGMENTS = 48;

    public SmeActorRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static boolean markersVisible() {
        return EditorViewport.INSTANCE.showsHelpers() || net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes();
    }

    @Override
    public boolean shouldRender(SmeActorEntity entity, Frustum frustum, double x, double y, double z) {
        if (EditorSceneState.INSTANCE.isHidden(entity)) {
            return false;
        }
        if (entity.kind() == ActorKind.VIDEO && com.dimalab.storymodengine.client.video.ActorVideo.texture(entity) != null) {
            double half = entity.propDouble("width") / 2.0 + 0.5;
            double height = com.dimalab.storymodengine.client.video.ActorVideo.screenHeight(entity, com.dimalab.storymodengine.client.video.ActorVideo.playerOf(entity)) + 0.5;
            AABB screen = new AABB(entity.getX() - half, entity.getY() - 0.5, entity.getZ() - half, entity.getX() + half, entity.getY() + height, entity.getZ() + half);
            if (frustum.isVisible(screen)) {
                return true;
            }
        }
        return markersVisible() && super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public void render(SmeActorEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (EditorSceneState.INSTANCE.isHidden(entity)) {
            return;
        }
        if (entity.kind() == ActorKind.VIDEO) {
            renderScreen(entity, poseStack, buffers, packedLight);
        }
        if (!markersVisible()) {
            return;
        }
        ActorKind kind = entity.kind();
        boolean selected = EditorSelection.isSelected(entity.getId());
        int color = selected ? 0xFFF0A63A : kind.color();
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;

        drawShapes(entity, kind, poseStack, buffers.getBuffer(RenderType.lines()), r, g, b, selected ? 1f : 0.8f);
        if (kind == ActorKind.VFX) {
            vfxHelpers(entity, selected, poseStack, buffers.getBuffer(RenderType.lines()), r, g, b);
        }
        drawIcon(kind, poseStack, buffers, color);
    }

    private void renderScreen(SmeActorEntity entity, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        ResourceLocation texture = com.dimalab.storymodengine.client.video.ActorVideo.texture(entity);
        if (texture == null) {
            return;
        }
        float halfWidth = (float) (entity.propDouble("width") / 2.0);
        float height = (float) com.dimalab.storymodengine.client.video.ActorVideo.screenHeight(entity, com.dimalab.storymodengine.client.video.ActorVideo.playerOf(entity));
        int light = entity.propBool("emissive") ? LightTexture.FULL_BRIGHT : packedLight;
        RenderType type = entity.propBool("doubleSided") ? RenderType.entityCutoutNoCull(texture) : RenderType.entityCutout(texture);
        poseStack.pushPose();
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-entity.getYRot()));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(entity.getXRot()));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normal = pose.normal();
        VertexConsumer consumer = buffers.getBuffer(type);
        int overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        consumer.vertex(matrix, -halfWidth, 0f, 0f).color(255, 255, 255, 255).uv(0f, 1f).overlayCoords(overlay).uv2(light).normal(normal, 0f, 0f, 1f).endVertex();
        consumer.vertex(matrix, halfWidth, 0f, 0f).color(255, 255, 255, 255).uv(1f, 1f).overlayCoords(overlay).uv2(light).normal(normal, 0f, 0f, 1f).endVertex();
        consumer.vertex(matrix, halfWidth, height, 0f).color(255, 255, 255, 255).uv(1f, 0f).overlayCoords(overlay).uv2(light).normal(normal, 0f, 0f, 1f).endVertex();
        consumer.vertex(matrix, -halfWidth, height, 0f).color(255, 255, 255, 255).uv(0f, 0f).overlayCoords(overlay).uv2(light).normal(normal, 0f, 0f, 1f).endVertex();
        poseStack.popPose();
    }

    private void drawIcon(ActorKind kind, PoseStack poseStack, MultiBufferSource buffers, int color) {
        UiIconRegion region = UiIcons.INSTANCE.region(kind.icon());
        if (region == null) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0, ICON_SIZE * 0.5, 0.0);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-ICON_SIZE, -ICON_SIZE, ICON_SIZE);
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = buffers.getBuffer(RenderType.textSeeThrough(ATLAS));
        int a = 230;
        int rr = (color >> 16) & 0xFF;
        int gg = (color >> 8) & 0xFF;
        int bb = color & 0xFF;
        consumer.vertex(matrix, -0.5f, -0.5f, 0f).color(rr, gg, bb, a).uv(region.getU1(), region.getV0()).uv2(LightTexture.FULL_BRIGHT).endVertex();
        consumer.vertex(matrix, -0.5f, 0.5f, 0f).color(rr, gg, bb, a).uv(region.getU1(), region.getV1()).uv2(LightTexture.FULL_BRIGHT).endVertex();
        consumer.vertex(matrix, 0.5f, 0.5f, 0f).color(rr, gg, bb, a).uv(region.getU0(), region.getV1()).uv2(LightTexture.FULL_BRIGHT).endVertex();
        consumer.vertex(matrix, 0.5f, -0.5f, 0f).color(rr, gg, bb, a).uv(region.getU0(), region.getV0()).uv2(LightTexture.FULL_BRIGHT).endVertex();
        poseStack.popPose();
    }

    private void drawShapes(SmeActorEntity entity, ActorKind kind, PoseStack poseStack, VertexConsumer lines, float r, float g, float b, float a) {
        switch (kind) {
            case ZONE, TRIGGER -> {
                ZoneRegistry.Zone zone = entity.zone();
                if (zone == null) {
                    return;
                }
                if (zone.box() != null) {
                    AABB box = zone.box().move(-entity.getX(), -entity.getY(), -entity.getZ());
                    LevelRenderer.renderLineBox(poseStack, lines, box, r, g, b, a);
                } else {
                    float radius = (float) zone.radius();
                    circle(poseStack, lines, 0f, 0f, 0f, radius, 0, r, g, b, a);
                    circle(poseStack, lines, 0f, 0f, 0f, radius, 1, r, g, b, a);
                    circle(poseStack, lines, 0f, 0f, 0f, radius, 2, r, g, b, a);
                }
            }
            case LIGHT -> circle(poseStack, lines, 0f, 0.05f, 0f, entity.propInt("level"), 1, r, g, b, a * 0.6f);
            case SOUND -> circle(poseStack, lines, 0f, 0.05f, 0f, (float) entity.propDouble("range"), 1, r, g, b, a * 0.6f);
            case PARTICLE -> {
                float spread = (float) entity.propDouble("spread");
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(-spread, 0.25 - spread, -spread, spread, 0.25 + spread, spread), r, g, b, a * 0.7f);
            }
            case CAMERA -> frustum(entity, poseStack, lines, r, g, b, a);
            case WAYPOINT -> waypointLink(entity, poseStack, lines, r, g, b, a);
        }
    }

    private void vfxHelpers(SmeActorEntity entity, boolean selected, PoseStack poseStack, VertexConsumer lines, float r, float g, float b) {
        Vec3 forward = Vec3.directionFromRotation(0f, entity.getYRot());
        Vec3 tip = forward.scale(0.9).add(0, 0.05, 0);
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(0.18);
        Vec3 back = tip.subtract(forward.scale(0.25));
        line(poseStack, lines, new Vec3(0, 0.05, 0), tip, r, g, b, 0.9f);
        line(poseStack, lines, tip, back.add(side), r, g, b, 0.9f);
        line(poseStack, lines, tip, back.subtract(side), r, g, b, 0.9f);
        if (!selected) {
            return;
        }
        circle(poseStack, lines, 0f, 0.05f, 0f, (float) entity.propDouble("range"), 1, r, g, b, 0.25f);
        EffectHandle handle = ActorVfx.handleOf(entity);
        AABB bounds = handle == null ? null : handle.bounds();
        if (bounds != null) {
            LevelRenderer.renderLineBox(poseStack, lines, bounds.move(-entity.getX(), -entity.getY(), -entity.getZ()), 0.35f, 0.9f, 1f, 0.9f);
        }
    }

    private void frustum(SmeActorEntity entity, PoseStack poseStack, VertexConsumer lines, float r, float g, float b, float a) {
        Vec3 forward = Vec3.directionFromRotation(entity.getXRot(), entity.getYRot());
        Vec3 up = Vec3.directionFromRotation(entity.getXRot() - 90f, entity.getYRot());
        Vec3 right = forward.cross(up).normalize();
        double halfFov = Math.toRadians(entity.propDouble("fov") / 2.0);
        double depth = 1.5;
        double halfHeight = Math.tan(halfFov) * depth;
        double halfWidth = halfHeight * 16.0 / 9.0;
        Vec3 origin = new Vec3(0, 0.25, 0);
        Vec3 center = origin.add(forward.scale(depth));
        Vec3[] corners = {
                center.add(up.scale(halfHeight)).add(right.scale(halfWidth)),
                center.add(up.scale(halfHeight)).subtract(right.scale(halfWidth)),
                center.subtract(up.scale(halfHeight)).subtract(right.scale(halfWidth)),
                center.subtract(up.scale(halfHeight)).add(right.scale(halfWidth)),
        };
        for (int i = 0; i < 4; i++) {
            line(poseStack, lines, origin, corners[i], r, g, b, a);
            line(poseStack, lines, corners[i], corners[(i + 1) % 4], r, g, b, a);
        }
        line(poseStack, lines, center.add(up.scale(halfHeight)), center.add(up.scale(halfHeight * 1.4)), r, g, b, a);
    }

    private void waypointLink(SmeActorEntity entity, PoseStack poseStack, VertexConsumer lines, float r, float g, float b, float a) {
        String next = entity.propString("next");
        if (next.isEmpty()) {
            return;
        }
        for (SmeActorEntity other : entity.level().getEntitiesOfClass(SmeActorEntity.class, entity.getBoundingBox().inflate(256.0))) {
            if (other.kind() == ActorKind.WAYPOINT && next.equals(other.actorName())) {
                Vec3 delta = other.position().subtract(entity.position());
                line(poseStack, lines, new Vec3(0, 0.1, 0), delta.add(0, 0.1, 0), r, g, b, a);
                return;
            }
        }
    }

    private static void line(PoseStack poseStack, VertexConsumer lines, Vec3 from, Vec3 to, float r, float g, float b, float a) {
        Matrix4f matrix = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        Vec3 direction = to.subtract(from);
        double length = direction.length();
        if (length < 1.0e-6) {
            return;
        }
        float nx = (float) (direction.x / length);
        float ny = (float) (direction.y / length);
        float nz = (float) (direction.z / length);
        lines.vertex(matrix, (float) from.x, (float) from.y, (float) from.z).color(r, g, b, a).normal(normal, nx, ny, nz).endVertex();
        lines.vertex(matrix, (float) to.x, (float) to.y, (float) to.z).color(r, g, b, a).normal(normal, nx, ny, nz).endVertex();
    }

    private static void circle(PoseStack poseStack, VertexConsumer lines, float cx, float cy, float cz, float radius, int axis,
                               float r, float g, float b, float a) {
        Vec3 previous = null;
        for (int i = 0; i <= CIRCLE_SEGMENTS; i++) {
            double angle = Math.PI * 2.0 * i / CIRCLE_SEGMENTS;
            double c = Math.cos(angle) * radius;
            double s = Math.sin(angle) * radius;
            Vec3 point = switch (axis) {
                case 0 -> new Vec3(cx, cy + c, cz + s);
                case 1 -> new Vec3(cx + c, cy, cz + s);
                default -> new Vec3(cx + c, cy + s, cz);
            };
            if (previous != null) {
                line(poseStack, lines, previous, point, r, g, b, a);
            }
            previous = point;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(SmeActorEntity entity) {
        return ATLAS;
    }
}

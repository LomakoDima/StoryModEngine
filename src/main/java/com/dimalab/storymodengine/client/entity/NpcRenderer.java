package com.dimalab.storymodengine.client.entity;

import com.dimalab.storymodengine.api.entity.NpcAnimationMode;
import com.dimalab.storymodengine.client.model.GltfEntityModel;
import com.dimalab.storymodengine.client.model.GltfModelLayer;
import com.dimalab.storymodengine.client.model.HumanoidPoser;
import com.dimalab.storymodengine.client.model.ModelInstance;
import com.dimalab.storymodengine.client.model.UiModelRenderContext;
import com.dimalab.storymodengine.client.model.animator.AnimationLayer;
import com.dimalab.storymodengine.client.model.animator.AnimationPlayMode;
import com.dimalab.storymodengine.client.model.animator.ClipAnimationLayerSpec;
import com.dimalab.storymodengine.client.model.animator.ClipLayer;
import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.entity.npc.NpcEntity;
import com.dimalab.storymodengine.common.model.attachment.ModelAttachCapabilities;
import com.dimalab.storymodengine.common.model.attachment.ModelAttachment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;

public class NpcRenderer extends LivingEntityRenderer<NpcEntity, GltfEntityModel<NpcEntity>> {

    private static final ResourceLocation TEXTURE = new ResourceLocation(StoryModEngine.MODID, "model/white");

    private static final int MANUAL_OVERRIDE_PRIORITY = 100;

    private final GltfModelLayer<NpcEntity> modelLayer;

    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, new GltfEntityModel<>(), 0.5f);
        this.modelLayer = new GltfModelLayer<>(this, context.getItemInHandRenderer(), NpcRenderer::modelNameOf, NpcEntity::skinOwner, this::poseNpc);
        addLayer(modelLayer);
    }

    private static String modelNameOf(NpcEntity npc) {
        String own = npc.modelName();
        if (!own.isEmpty()) {
            return own;
        }
        ModelAttachment attachment = Capabilities.get(npc, ModelAttachCapabilities.MODEL_ATTACHMENT);
        return attachment != null ? attachment.modelName : "";
    }

    private void poseNpc(ModelInstance instance, net.minecraft.world.entity.LivingEntity entity,
                         float limbSwing, float limbSwingAmount, float ageInTicks,
                         float netHeadYaw, float headPitch, float partialTick) {
        if (entity instanceof NpcEntity npc) {
            applyClipOverride(instance, npc);
        }
        if (instance.definition().metadata().hasAnimationController()) {
            return;
        }
        HumanoidPoser.pose(instance, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch,
                entity.getAttackAnim(partialTick));
    }

    private void applyClipOverride(ModelInstance instance, NpcEntity npc) {
        boolean portraitClip = UiModelRenderContext.isActive() && UiModelRenderContext.clipOverride() != null;
        String clip = portraitClip ? UiModelRenderContext.clipOverride() : npc.animation();
        NpcAnimationMode mode = portraitClip ? UiModelRenderContext.clipMode() : npc.animationMode();
        if (!portraitClip) {
            portraitClipsPlayedOnce.remove(instance);
        }
        AnimationLayer current = instance.animator().layer(ModelInstance.PLAY_LAYER_ID);
        boolean playing = !clip.isEmpty() && clip.equals(current != null ? current.clipName() : null);
        if (!clip.isEmpty() && !playing) {
            if (portraitClip && mode == NpcAnimationMode.ONCE && clip.equals(portraitClipsPlayedOnce.get(instance))) {
                return;
            }
            instance.animator().removeLayer(ModelInstance.PLAY_LAYER_ID);
            ClipAnimationLayerSpec spec = ClipAnimationLayerSpec.of(ModelInstance.PLAY_LAYER_ID, clip)
                    .withPlayMode(toPlayMode(mode))
                    .withPriority(MANUAL_OVERRIDE_PRIORITY)
                    .withRemoveOnEnd(mode == NpcAnimationMode.ONCE);
            instance.animator().addLayer(new ClipLayer(spec));
            if (portraitClip && mode == NpcAnimationMode.ONCE) {
                portraitClipsPlayedOnce.put(instance, clip);
            }
        } else if (clip.isEmpty() && current != null) {
            instance.animator().removeLayer(ModelInstance.PLAY_LAYER_ID);
        }
    }

    private final Map<ModelInstance, String> portraitClipsPlayedOnce = new WeakHashMap<>();

    @Override
    protected boolean shouldShowName(NpcEntity entity) {
        return !UiModelRenderContext.isActive() && super.shouldShowName(entity);
    }

    private static AnimationPlayMode toPlayMode(NpcAnimationMode mode) {
        return switch (mode) {
            case ONCE -> AnimationPlayMode.ONCE;
            case FREEZE -> AnimationPlayMode.CLAMP_FOREVER;
            case LOOP -> AnimationPlayMode.LOOP;
        };
    }

    @Nullable
    @Override
    protected RenderType getRenderType(NpcEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        return null;
    }

    private final Matrix4f cullingWorldScratch = new Matrix4f();

    @Override
    public boolean shouldRender(NpcEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        if (!entity.shouldRender(camX, camY, camZ)) {
            return false;
        }
        if (entity.noCulling) {
            return true;
        }
        ModelInstance instance = modelLayer.instanceFor(entity);
        if (instance == null || instance.definition().metadata().disableInstanceCulling()) {
            return super.shouldRender(entity, frustum, camX, camY, camZ);
        }
        Matrix4f entityWorld = cullingWorldScratch.identity()
                .translate((float) entity.getX(), (float) entity.getY(), (float) entity.getZ())
                .rotateY((float) Math.toRadians(180.0f - entity.yBodyRot))
                .scale(entity.npcScale());
        AABB box = instance.worldCullingBox(entityWorld);
        if (box == null) {
            return super.shouldRender(entity, frustum, camX, camY, camZ);
        }
        return frustum.isVisible(box.inflate(0.1D));
    }

    @Override
    protected void scale(NpcEntity entity, PoseStack poseStack, float partialTick) {
        float scale = entity.npcScale();
        if (scale != 1.0F) {
            poseStack.scale(scale, scale, scale);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(NpcEntity entity) {
        return TEXTURE;
    }

    @Override
    protected float getFlipDegrees(NpcEntity entity) {
        ModelInstance instance = modelLayer.instanceFor(entity);
        if (instance != null && instance.definition().metadata().hasAnimationController()) {
            return 0.0F;
        }
        return super.getFlipDegrees(entity);
    }
}

package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.common.capabilities.Capabilities;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.attachment.MaterialOverrideCapabilities;
import com.dimalab.storymodengine.common.model.attachment.MaterialOverrides;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.function.Function;

public class GltfModelLayer<T extends LivingEntity> extends RenderLayer<T, GltfEntityModel<T>> {

    private static final float VANILLA_MODEL_Y_OFFSET = 1.501F;
    private static final Quaternionf heldItemRotationScratch = new Quaternionf();

    private static final ModelInstanceStore UI_INSTANCES = new ModelInstanceStore();

    private final ModelRenderer modelRenderer = new ModelRenderer();
    private final ModelInstanceStore instances = new ModelInstanceStore();
    private final ItemInHandRenderer itemInHandRenderer;
    private final Function<T, String> modelNameOf;
    private final Function<T, String> skinOwnerOf;
    private final HumanoidPoseSource poseSource;

    @FunctionalInterface
    public interface PoseHook {
        void afterPose(ModelInstance instance, org.joml.Matrix4f modelToView);
    }

    @FunctionalInterface
    public interface HumanoidPoseSource {
        void pose(ModelInstance instance, LivingEntity entity, float limbSwing, float limbSwingAmount,
                  float ageInTicks, float netHeadYaw, float headPitch, float partialTick);
    }

    public GltfModelLayer(RenderLayerParent<T, GltfEntityModel<T>> parent, ItemInHandRenderer itemInHandRenderer,
                          Function<T, String> modelNameOf, Function<T, String> skinOwnerOf, HumanoidPoseSource poseSource) {
        super(parent);
        this.itemInHandRenderer = itemInHandRenderer;
        this.modelNameOf = modelNameOf;
        this.skinOwnerOf = skinOwnerOf;
        this.poseSource = poseSource;
    }

    public ModelInstance instanceFor(T entity) {
        String modelName = modelNameOf.apply(entity);
        if (modelName == null || modelName.isEmpty()) {
            return null;
        }
        ModelDefinition definition = LazyModelLoader.resolveOrRequestByName(modelName);
        return instances.instanceFor(entity, definition);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        String modelName = modelNameOf.apply(entity);
        if (modelName == null || modelName.isEmpty()) {
            return;
        }
        String skinOwner = skinOwnerOf.apply(entity);
        draw(modelRenderer, instances, itemInHandRenderer, entity, modelName, skinOwner == null ? "" : skinOwner, poseSource,
                poseStack, bufferSource, packedLight, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
    }

    static void draw(ModelRenderer modelRenderer, ModelInstanceStore instances, ItemInHandRenderer itemInHandRenderer,
                     LivingEntity entity, String modelName, String skinOwner, HumanoidPoseSource poseSource,
                     PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                     float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                     float netHeadYaw, float headPitch) {
        drawWith(modelRenderer, instances, itemInHandRenderer, entity, modelName, skinOwner, poseSource,
                poseStack, bufferSource, packedLight, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch,
                entity, Map.of(), true, null);
    }

    public static ModelInstance drawWith(ModelRenderer modelRenderer, ModelInstanceStore instances, ItemInHandRenderer itemInHandRenderer,
                     LivingEntity entity, String modelName, String skinOwner, HumanoidPoseSource poseSource,
                     PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                     float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                     float netHeadYaw, float headPitch, Object ownerKey, Map<String, ModelRenderer.NodeOverride> nodeOverrides,
                     boolean heldItems, PoseHook poseHook) {
        boolean portrait = UiModelRenderContext.isActive();
        ModelInstanceStore store = portrait ? UI_INSTANCES : instances;
        Object owner = portrait ? UiModelRenderContext.instanceKey() : ownerKey;
        ModelDefinition definition = LazyModelLoader.resolveOrRequestByName(modelName);
        ModelInstance instance = store.instanceFor(owner, definition);
        if (instance == null) {
            return null;
        }

        AnimEvalContext animContext = instance.animContext();
        animContext.entity = entity;
        animContext.partialTick = partialTick;
        animContext.bodyYaw = entity.yBodyRot;
        animContext.headYaw = netHeadYaw;
        animContext.headPitch = headPitch;
        animContext.headBodyYawDelta = Mth.wrapDegrees(netHeadYaw);
        double dx = entity.getX() - entity.xo;
        double dz = entity.getZ() - entity.zo;
        float blocksPerTick = (float) Math.sqrt(dx * dx + dz * dz);
        animContext.horizontalSpeed = blocksPerTick;
        animContext.signedHorizontalSpeed = blocksPerTick * 20f;
        animContext.eventEntity = portrait ? null : entity;
        animContext.limbSwing = limbSwing;
        animContext.limbSwingAmount = limbSwingAmount;

        if (portrait || shouldFullyPose(entity)) {
            float delta = store.deltaSeconds(owner, ageInTicks);
            if (!portrait && instance.locomotion() != null) {
                instance.locomotion().update(instance, entity, animContext, partialTick, delta);
            }
            instance.advanceAndPoseWith(delta,
                    () -> poseSource.pose(instance, entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, partialTick));
        }

        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);

        poseStack.pushPose();
        poseStack.translate(0.0F, VANILLA_MODEL_Y_OFFSET, 0.0F);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        if (!portrait && poseHook != null) {
            poseHook.afterPose(instance, poseStack.last().pose());
        }
        if (!portrait) {
            ModelPoses.record(entity, instance, poseStack.last().pose());
        }

        MaterialOverrides overrides = Capabilities.get(entity, MaterialOverrideCapabilities.OVERRIDES);
        modelRenderer.setNodeOverrides(nodeOverrides);
        try {
            modelRenderer.render(instance, poseStack, bufferSource, packedLight, overlay, skinOwner == null ? "" : skinOwner,
                    overrides == null ? Map.of() : overrides.byName);
        } finally {
            modelRenderer.setNodeOverrides(Map.of());
        }
        if (heldItems) {
            renderHeldItem(itemInHandRenderer, entity, instance, poseStack, bufferSource, packedLight);
        }
        poseStack.popPose();
        return instance;
    }

    public static void renderPosed(ModelRenderer modelRenderer, ModelInstance instance, LivingEntity entity, String skinOwner,
                                   PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                                   Map<String, ModelRenderer.NodeOverride> nodeOverrides) {
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
        poseStack.pushPose();
        poseStack.translate(0.0F, VANILLA_MODEL_Y_OFFSET, 0.0F);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        modelRenderer.setNodeOverrides(nodeOverrides);
        try {
            modelRenderer.render(instance, poseStack, bufferSource, packedLight, overlay, skinOwner == null ? "" : skinOwner, Map.of());
        } finally {
            modelRenderer.setNodeOverrides(Map.of());
        }
        poseStack.popPose();
    }

    private static final double LOD_NEAR_DISTANCE_SQ = 16.0 * 16.0;
    private static final double LOD_MID_DISTANCE_SQ = 32.0 * 32.0;

    private static boolean shouldFullyPose(LivingEntity entity) {
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distanceSq = entity.distanceToSqr(cameraPos.x, cameraPos.y, cameraPos.z);
        if (distanceSq <= LOD_NEAR_DISTANCE_SQ) {
            return true;
        }
        int rate = distanceSq <= LOD_MID_DISTANCE_SQ ? 2 : 3;
        return (RenderFrameClock.currentFrame() + entity.getId()) % rate == 0;
    }

    private static void renderHeldItem(ItemInHandRenderer itemInHandRenderer, LivingEntity entity, ModelInstance instance,
                                        PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        boolean leftHanded = entity.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        ItemStack main = entity.getMainHandItem();
        ItemStack off = entity.getOffhandItem();
        renderHandItem(itemInHandRenderer, entity, instance, poseStack, bufferSource, packedLight, main, leftHanded);
        if (!off.isEmpty() && instance.nodesByName().containsKey(leftHanded ? ItemAnchor.RIGHT_HAND_ITEM_NODE : ItemAnchor.LEFT_HAND_ITEM_NODE)) {
            renderHandItem(itemInHandRenderer, entity, instance, poseStack, bufferSource, packedLight, off, !leftHanded);
        }
    }

    private static void renderHandItem(ItemInHandRenderer itemInHandRenderer, LivingEntity entity, ModelInstance instance,
                                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                                       ItemStack held, boolean leftHand) {
        if (held.isEmpty()) {
            return;
        }
        RuntimeNode anchor = instance.nodesByName().get(leftHand ? ItemAnchor.LEFT_HAND_ITEM_NODE : ItemAnchor.RIGHT_HAND_ITEM_NODE);
        if (anchor == null && leftHand) {
            return;
        }
        poseStack.pushPose();
        if (anchor != null) {
            poseStack.mulPoseMatrix(anchor.globalMatrix());
            poseStack.mulPose(heldItemRotationScratch.identity().rotateX((float) Math.toRadians(ItemAnchor.CORRECTION_PITCH_DEGREES)));
        } else {
            RuntimeNode hand = instance.nodesByName().get(ItemAnchor.LEGACY_RIGHT_HAND_BONE);
            if (hand == null) {
                poseStack.popPose();
                return;
            }
            poseStack.mulPoseMatrix(hand.globalMatrix());
            poseStack.translate(0.0F, ItemAnchor.LEGACY_FIST_OFFSET_Y, 0.0F);
            poseStack.mulPose(heldItemRotationScratch.identity().rotateX((float) Math.toRadians(ItemAnchor.LEGACY_PITCH_DEGREES)));
            poseStack.mulPose(heldItemRotationScratch.identity().rotateY((float) Math.toRadians(ItemAnchor.LEGACY_YAW_DEGREES)));
        }
        itemInHandRenderer.renderItem(entity, held,
                leftHand ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                leftHand, poseStack, bufferSource, packedLight);
        poseStack.popPose();
    }

    public static final class ItemAnchor {
        public static final String RIGHT_HAND_ITEM_NODE = "RightHandItem";
        public static final String LEFT_HAND_ITEM_NODE = "LeftHandItem";
        public static final float CORRECTION_PITCH_DEGREES = -90.0F;

        public static final String LEGACY_RIGHT_HAND_BONE = "rightHand";
        public static final float LEGACY_FIST_OFFSET_Y = -0.4375F;
        public static final float LEGACY_PITCH_DEGREES = -90.0F;
        public static final float LEGACY_YAW_DEGREES = 180.0F;

        private ItemAnchor() {
        }
    }
}

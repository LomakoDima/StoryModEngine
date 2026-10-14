package com.dimalab.storymodengine.client.item;

import com.dimalab.storymodengine.client.model.LazyModelLoader;
import com.dimalab.storymodengine.client.model.ModelInstance;
import com.dimalab.storymodengine.client.model.ModelInstanceStore;
import com.dimalab.storymodengine.client.model.ModelRenderer;
import com.dimalab.storymodengine.client.model.RuntimeNode;
import com.dimalab.storymodengine.common.item.ItemDefinition;
import com.dimalab.storymodengine.common.item.SmeDefinedItem;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.physics.ModelBounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

public final class SmeItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static SmeItemRenderer instance;

    private static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            return instance();
        }
    };

    private final ModelRenderer renderer = new ModelRenderer();
    private final ModelInstanceStore instances = new ModelInstanceStore();
    private final Map<ModelDefinition, ModelBounds> bounds = new WeakHashMap<>();

    private SmeItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static IClientItemExtensions extensions() {
        return EXTENSIONS;
    }

    public static SmeItemRenderer instance() {
        if (instance == null) instance = new SmeItemRenderer();
        return instance;
    }

    public static String contextKey(ItemDisplayContext context) {
        return switch (context) {
            case GUI -> "gui";
            case GROUND -> "ground";
            case FIXED -> "fixed";
            case HEAD -> "head";
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> "first_person";
            default -> "third_person";
        };
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(stack.getItem() instanceof SmeDefinedItem item)) return;
        ItemDefinition definition = item.definition();
        if (!definition.usesModel()) return;
        render(definition, context, poseStack, buffers, light, overlay);
    }

    public void render(ItemDefinition definition, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        ModelDefinition model = LazyModelLoader.resolveOrRequestByName(definition.model());
        if (model == null) return;
        ModelInstance modelInstance = instances.instanceFor(definition.id(), model);
        if (modelInstance == null) return;
        for (RuntimeNode root : modelInstance.roots()) {
            root.resetPoseRecursive();
            root.updateHierarchy();
        }
        ModelBounds box = bounds.computeIfAbsent(model, ModelBounds::of);
        float extent = Math.max(box.sizeX(), Math.max(box.sizeY(), box.sizeZ()));
        float fit = extent > 1.0e-4f ? 1.0f / extent : 1.0f;
        Vector3f center = box.center(new Vector3f());
        ItemDefinition.Display display = definition.displayFor(contextKey(context));
        poseStack.pushPose();
        poseStack.translate(0.5f, 0.5f, 0.5f);
        poseStack.translate(display.offset()[0] / 16f, display.offset()[1] / 16f, display.offset()[2] / 16f);
        poseStack.mulPose(Axis.YP.rotationDegrees(display.rotation()[1]));
        poseStack.mulPose(Axis.XP.rotationDegrees(display.rotation()[0]));
        poseStack.mulPose(Axis.ZP.rotationDegrees(display.rotation()[2]));
        poseStack.scale(display.scale()[0] * fit, display.scale()[1] * fit, display.scale()[2] * fit);
        poseStack.translate(-center.x, -center.y, -center.z);
        renderer.render(modelInstance, poseStack, buffers, light, overlay, "", null);
        poseStack.popPose();
    }
}

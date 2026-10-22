package com.dimalab.storymodengine.client.model;

import com.dimalab.storymodengine.api.model.LayerBlendMode;
import com.dimalab.storymodengine.client.model.animator.AnimationLayer;
import com.dimalab.storymodengine.client.model.animator.AnimationPlayMode;
import com.dimalab.storymodengine.client.model.animator.AnimatorLayerSpec;
import com.dimalab.storymodengine.client.model.animator.AnimatorPresets;
import com.dimalab.storymodengine.client.model.animator.ClipAnimationLayerSpec;
import com.dimalab.storymodengine.client.model.animator.ClipLayer;
import com.dimalab.storymodengine.client.model.animator.PoseTarget;
import com.dimalab.storymodengine.client.model.animator.expr.AnimEvalContext;
import com.dimalab.storymodengine.client.model.gpu.GpuSkinBuffers;
import com.dimalab.storymodengine.client.model.locomotion.HumanoidLocomotion;
import com.dimalab.storymodengine.client.model.locomotion.LocomotionState;
import com.dimalab.storymodengine.common.model.AnimationClip;
import com.dimalab.storymodengine.common.model.ModelDefinition;
import com.dimalab.storymodengine.common.model.ModelNode;
import com.dimalab.storymodengine.common.model.Primitive;
import com.dimalab.storymodengine.common.model.Skin;
import com.dimalab.storymodengine.common.model.physics.ModelBounds;
import com.dimalab.storymodengine.common.model.physics.ModelPhysics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModelInstance {

    public static final String PLAY_LAYER_ID = "play";

    private final ModelDefinition definition;
    private final List<RuntimeNode> roots = new ArrayList<>();
    private final Map<Integer, RuntimeNode> nodesByIndex = new LinkedHashMap<>();
    private final Map<String, RuntimeNode> nodesByName = new LinkedHashMap<>();
    private final ModelAnimator animator = new ModelAnimator();
    private final AnimEvalContext animContext = new AnimEvalContext();
    private final PoseTarget poseTarget;
    private final Map<Primitive, GpuSkinBuffers> gpuSkinBuffers = new IdentityHashMap<>();
    private final List<PoseModifier> modifiers = new ArrayList<>();
    private final LocomotionState locomotion;

    private static final long UNPOSED_FRAME = -1L;
    private long posedFrame = UNPOSED_FRAME;

    private final Vector3f cullingWorldMin = new Vector3f();
    private final Vector3f cullingWorldMax = new Vector3f();
    private final Vector3f cullingCorner = new Vector3f();
    private final Matrix4f cullingCombined = new Matrix4f();

    public ModelInstance(ModelDefinition definition) {
        this.definition = definition;
        for (ModelNode root : definition.roots()) {
            RuntimeNode runtimeRoot = new RuntimeNode(root, null);
            roots.add(runtimeRoot);
            runtimeRoot.index(nodesByIndex);
        }
        for (RuntimeNode node : nodesByIndex.values()) {
            nodesByName.putIfAbsent(node.definition().name(), node);
        }
        Map<String, AnimationClip> animationsByName = new LinkedHashMap<>();
        for (AnimationClip clip : definition.animations()) {
            animationsByName.put(clip.name(), clip);
        }
        this.poseTarget = new PoseTarget(nodesByIndex, animationsByName);
        this.animContext.events = definition.metadata().events();
        if (definition.metadata().hasAnimationController()) {
            for (AnimatorLayerSpec spec : AnimatorPresets.get(definition.metadata().animationController())) {
                animator.addLayer(AnimationLayer.forSpec(spec));
            }
        }
        this.locomotion = HumanoidLocomotion.create(this);
        this.animContext.locomotion = locomotion;
        pose();
    }

    public LocomotionState locomotion() {
        return locomotion;
    }

    public AnimEvalContext animContext() {
        return animContext;
    }

    public ModelDefinition definition() {
        return definition;
    }

    public List<RuntimeNode> roots() {
        return roots;
    }

    public Map<Integer, RuntimeNode> nodesByIndex() {
        return nodesByIndex;
    }

    public Map<String, RuntimeNode> nodesByName() {
        return nodesByName;
    }

    public AABB worldCullingBox(Matrix4f entityWorld) {
        Map<Integer, ModelBounds> perNode = ModelPhysics.perNodeBounds(definition);
        Vector3f worldMin = cullingWorldMin.set(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
        Vector3f worldMax = cullingWorldMax.set(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
        Vector3f corner = cullingCorner;
        Matrix4f combined = cullingCombined;
        boolean any = false;
        for (RuntimeNode node : nodesByIndex.values()) {
            ModelBounds local = perNode.get(node.definition().index());
            if (local == null) {
                continue;
            }
            combined.set(entityWorld).mul(node.globalMatrix());
            for (int i = 0; i < 8; i++) {
                corner.set(
                        (i & 1) == 0 ? local.min().x : local.max().x,
                        (i & 2) == 0 ? local.min().y : local.max().y,
                        (i & 4) == 0 ? local.min().z : local.max().z);
                combined.transformPosition(corner);
                worldMin.min(corner);
                worldMax.max(corner);
                any = true;
            }
        }
        return any ? new AABB(worldMin.x, worldMin.y, worldMin.z, worldMax.x, worldMax.y, worldMax.z) : null;
    }

    public ModelAnimator animator() {
        return animator;
    }

    public List<PoseModifier> modifiers() {
        return modifiers;
    }

    public void addModifier(PoseModifier modifier) {
        modifiers.add(modifier);
    }

    public void removeModifier(PoseModifier modifier) {
        modifiers.remove(modifier);
    }

    public void updateHierarchy() {
        for (RuntimeNode root : roots) {
            root.updateHierarchy();
        }
    }

    public GpuSkinBuffers gpuSkinBuffersFor(Primitive primitive, Skin skin) {
        GpuSkinBuffers existing = gpuSkinBuffers.get(primitive);
        if (existing == null) {
            GpuSkinBuffers fresh = new GpuSkinBuffers(primitive, skin);
            gpuSkinBuffers.put(primitive, fresh);
            return fresh;
        }

        ShaderInstance entityShader = GameRenderer.getRendertypeEntityCutoutNoCullShader();
        if (entityShader == null || existing.builtForProgramId() == entityShader.getId()) {
            return existing;
        }
        existing.destroy();
        GpuSkinBuffers fresh = new GpuSkinBuffers(primitive, skin);
        gpuSkinBuffers.put(primitive, fresh);
        return fresh;
    }

    public void destroyGpuResources() {
        for (GpuSkinBuffers buffers : gpuSkinBuffers.values()) {
            buffers.destroy();
        }
        gpuSkinBuffers.clear();
    }

    public AnimationLayer play(String animationName, boolean loop) {
        animator.clear();
        AnimationClip clip = definition.animation(animationName);
        if (clip == null) {
            return null;
        }
        ClipAnimationLayerSpec spec = ClipAnimationLayerSpec.of(PLAY_LAYER_ID, animationName)
                .withPlayMode(loop ? AnimationPlayMode.LOOP : AnimationPlayMode.ONCE)
                .withRemoveOnEnd(false);
        return animator.addLayer(new ClipLayer(spec));
    }

    public void advance(float deltaSeconds) {
        if (!beginFrame()) {
            return;
        }
        animContext.deltaTime = deltaSeconds;
        animContext.time += deltaSeconds;
        pose();
    }

    public void seek(float seconds) {
        posedFrame = RenderFrameClock.currentFrame();
        animContext.deltaTime = Math.max(0f, seconds);
        animContext.time += animContext.deltaTime;
        pose();
    }

    public void advanceAndPoseWith(float deltaSeconds, Runnable procedural) {
        if (!beginFrame()) {
            return;
        }
        animContext.deltaTime = deltaSeconds;
        animContext.time += deltaSeconds;
        poseWith(procedural);
    }

    private boolean beginFrame() {
        long frame = RenderFrameClock.currentFrame();
        if (frame == posedFrame) {
            return false;
        }
        posedFrame = frame;
        return true;
    }

    public void pose() {
        poseWith(null);
    }

    public void poseWith(Runnable procedural) {
        animContext.temporaries.clear();
        animContext.beginCurves();
        for (RuntimeNode root : roots) {
            root.resetPoseRecursive();
        }
        animator.applyTo(poseTarget, animContext);
        if (procedural != null) {
            procedural.run();
        }
        updateHierarchy();
        if (!modifiers.isEmpty()) {
            for (PoseModifier modifier : modifiers) {
                modifier.apply(this, animContext);
                updateHierarchy();
            }
        }
    }
}

package com.dimalab.storymodengine.client.playermodel

import com.dimalab.storymodengine.client.model.GltfModelLayer
import com.dimalab.storymodengine.client.model.IrisCompat
import com.dimalab.storymodengine.client.model.LazyModelLoader
import com.dimalab.storymodengine.client.model.ModelInstance
import com.dimalab.storymodengine.client.model.ModelInstanceStore
import com.dimalab.storymodengine.client.model.ModelRenderer
import com.dimalab.storymodengine.client.model.ModelRenderer.NodeOverride
import com.dimalab.storymodengine.common.capabilities.Capabilities
import com.dimalab.storymodengine.common.model.attachment.ModelAttachCapabilities
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.entity.layers.CapeLayer
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer
import net.minecraft.client.renderer.entity.layers.RenderLayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Pose
import net.minecraft.world.item.ItemDisplayContext
import com.mojang.math.Axis
import java.util.WeakHashMap

object PlayerModelRenderer {

    const val CLASSIC = "player_model"
    const val SLIM = "player_model_slim"


    private val FIRST_PERSON_HIDDEN = listOf("Head")
    private val SWIM_HIDDEN = listOf("body", "body_layer", "bodyUp", "bodyUp_layer", "Chestplate", "ChestplateUp", "Belt")
    private val FIRST_PERSON_OWNER = Any()
    private val ARMS = listOf("RightArm", "LeftArm")
    private val NO_POSE = GltfModelLayer.HumanoidPoseSource { _, _, _, _, _, _, _, _ -> }

    private val renderer = ModelRenderer()
    private val armorRenderer = ModelRenderer()
    private val instances = ModelInstanceStore()
    private val armorInstances = ModelInstanceStore()
    private val armorKeys = WeakHashMap<Entity, Any>()

    private var limbSwing = 0f
    private var limbSwingAmount = 0f
    private var ageInTicks = 0f
    private var netHeadYaw = 0f
    private var headPitch = 0f
    private var drawn: Entity? = null

    @JvmStatic
    fun handles(entity: Entity): Boolean {
        if (entity !is AbstractClientPlayer || !PlayerModelSettings.enabled) return false
        val attachment = Capabilities.get(entity, ModelAttachCapabilities.MODEL_ATTACHMENT)
        return attachment == null || attachment.modelName.isEmpty()
    }

    private fun modelName(player: AbstractClientPlayer): String = if (player.modelName == "slim") SLIM else CLASSIC

    @JvmStatic
    fun ready(entity: Entity): Boolean {
        if (entity !is AbstractClientPlayer || !handles(entity)) return false
        return LazyModelLoader.resolveOrRequestByName(modelName(entity)) != null
    }

    @JvmStatic
    fun rotations(entity: LivingEntity, poseStack: PoseStack, bodyYaw: Float, partialTick: Float): Boolean {
        if (!ready(entity)) return false
        if (entity.deathTime > 0) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw))
            return true
        }
        return false
    }

    @JvmStatic
    fun captureAnim(entity: Entity, limbSwing: Float, limbSwingAmount: Float, ageInTicks: Float, netHeadYaw: Float, headPitch: Float) {
        this.limbSwing = limbSwing
        this.limbSwingAmount = limbSwingAmount
        this.ageInTicks = ageInTicks
        this.netHeadYaw = netHeadYaw
        this.headPitch = headPitch
        if (drawn === entity) drawn = null
    }

    @JvmStatic
    fun draw(entity: LivingEntity, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int): Boolean {
        val player = entity as? AbstractClientPlayer ?: return false
        if (!handles(player)) return false
        val slim = modelName(player) == SLIM
        val firstPerson = FirstPersonBody.isRendering(player)
        val minecraft = Minecraft.getInstance()
        val ownSleepingView = player.isSleeping && player === minecraft.cameraEntity && minecraft.options.cameraType.isFirstPerson
        val hideHead = (firstPerson || ownSleepingView) && !IrisCompat.isRenderingShadowPass()
        val hideTorso = firstPerson && player.isSwimming
        val armor = PlayerArmor.overrides(player)
        val overrides = HashMap<String, NodeOverride>()
        if (!slim) overrides.putAll(armor.overrides)
        if (hideHead) for (name in FIRST_PERSON_HIDDEN) overrides[name] = NodeOverride.HIDDEN_TREE
        if (hideTorso) for (name in SWIM_HIDDEN) overrides[name] = NodeOverride.HIDDEN
        val partialTick = (ageInTicks - player.tickCount).coerceIn(0f, 1f)
        val instance = GltfModelLayer.drawWith(
            renderer, instances, minecraft.entityRenderDispatcher.itemInHandRenderer, player,
            if (slim) SLIM else CLASSIC, ModelRenderer.TEXTURE_PREFIX + player.skinTextureLocation,
            NO_POSE, poseStack, bufferSource, packedLight,
            limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch,
            if (firstPerson) FIRST_PERSON_OWNER else player, overrides,
            !player.isSleeping && !(firstPerson && FirstPersonArms.itemsInView(player, partialTick)),
            if (firstPerson) GltfModelLayer.PoseHook { posed, modelToView -> FirstPersonArms.apply(posed, modelToView, player, partialTick) } else null,
        ) ?: return false
        if (slim && armor.any) {
            drawSlimArmor(player, instance, armor.overrides, hideHead, hideTorso, poseStack, bufferSource, packedLight)
        }
        if (firstPerson && FirstPersonArms.itemsInView(player, partialTick)) {
            drawFirstPersonItems(player, partialTick, bufferSource, packedLight)
        }
        drawn = player
        return true
    }

    private fun drawFirstPersonItems(player: AbstractClientPlayer, partialTick: Float, bufferSource: MultiBufferSource, packedLight: Int) {
        val itemRenderer = Minecraft.getInstance().entityRenderDispatcher.itemInHandRenderer
        for (hand in FirstPersonHands.hands(player, partialTick)) {
            val matrix = hand.item ?: continue
            val pose = PoseStack()
            pose.last().pose().set(matrix)
            FirstPersonArms.itemCorrection(hand.right)?.let { pose.last().pose().translateLocal(it) }
            pose.last().normal().set(org.joml.Matrix3f(matrix).normal())
            itemRenderer.renderItem(
                player, hand.stack,
                if (hand.right) ItemDisplayContext.FIRST_PERSON_RIGHT_HAND else ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                !hand.right, pose, bufferSource, packedLight,
            )
        }
    }

    private fun drawSlimArmor(
        player: AbstractClientPlayer, posed: ModelInstance, armor: Map<String, NodeOverride>, hideHead: Boolean, hideTorso: Boolean,
        poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int,
    ) {
        val definition = LazyModelLoader.resolveOrRequestByName(CLASSIC) ?: return
        val key = armorKeys.getOrPut(player) { Any() }
        val instance = armorInstances.instanceFor(key, definition) ?: return
        val source = posed.nodesByName()
        for (root in instance.roots()) root.resetPoseRecursive()
        for ((name, node) in instance.nodesByName()) {
            val from = source[name] ?: continue
            node.translation().set(from.translation())
            node.rotation().set(from.rotation())
            node.scale().set(from.scale())
        }
        for (root in instance.roots()) root.updateHierarchy()
        for (name in ARMS) {
            val from = source[name] ?: continue
            instance.nodesByName()[name]?.updateHierarchyAt(from.globalMatrix())
        }
        val overrides = HashMap(PlayerArmor.armorOnly(definition))
        overrides.putAll(armor)
        if (hideHead) for (name in FIRST_PERSON_HIDDEN) overrides[name] = NodeOverride.HIDDEN_TREE
        if (hideTorso) for (name in SWIM_HIDDEN) overrides[name] = NodeOverride.HIDDEN
        GltfModelLayer.renderPosed(armorRenderer, instance, player, "", poseStack, bufferSource, packedLight, overrides)
    }

    @JvmStatic
    fun skipLayer(layer: RenderLayer<*, *>, entity: Entity): Boolean {
        if (drawn !== entity) return false
        if (layer is HumanoidArmorLayer<*, *, *> || layer is ItemInHandLayer<*, *>) return true
        if (!FirstPersonBody.isRendering(entity)) return false
        if (layer is CustomHeadLayer<*, *> || layer is Deadmau5EarsLayer) return true
        return layer is CapeLayer && (entity as? AbstractClientPlayer)?.isSwimming == true
    }
}

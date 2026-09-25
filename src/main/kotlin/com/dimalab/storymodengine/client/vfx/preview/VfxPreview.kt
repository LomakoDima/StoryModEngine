package com.dimalab.storymodengine.client.vfx.preview

import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import net.minecraft.client.Minecraft

object VfxPreview {

    var scene: VfxPreviewScene? = null
        private set
    var inWorld = false

    fun open(): VfxPreviewScene {
        val existing = scene
        if (existing != null) return existing
        val created = VfxPreviewScene()
        scene = created
        return created
    }

    fun close() {
        scene?.dispose()
        scene = null
        inWorld = false
    }

    fun frame() {
        if (Minecraft.getInstance().isPaused) return
        scene?.frame()
    }

    fun worldEffects(): List<EffectInstance> {
        if (!inWorld) return emptyList()
        return scene?.instances ?: emptyList()
    }

    fun previewParticles(): Int = scene?.particleCount ?: 0
}

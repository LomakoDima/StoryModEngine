package com.dimalab.storymodengine.client.vfx.preview

import com.dimalab.storymodengine.client.vfx.sim.EffectInstance
import net.minecraft.client.Minecraft

object VfxPreview {

    var scene: VfxPreviewScene? = null
        private set
    var inWorld = false

    private val live = LinkedHashSet<VfxPreviewScene>()

    fun activate(target: VfxPreviewScene) {
        live += target
        scene = target
    }

    fun release(target: VfxPreviewScene) {
        live -= target
        if (scene !== target) return
        scene = live.lastOrNull()
        inWorld = false
    }

    fun closeAll() {
        for (target in live.toList()) target.dispose()
        live.clear()
        scene = null
        inWorld = false
    }

    fun frame() {
        if (Minecraft.getInstance().isPaused) return
        for (target in live.toList()) target.frame()
    }

    fun worldEffects(): List<EffectInstance> {
        if (!inWorld) return emptyList()
        return scene?.instances ?: emptyList()
    }

    fun previewParticles(): Int = scene?.particleCount ?: 0
}

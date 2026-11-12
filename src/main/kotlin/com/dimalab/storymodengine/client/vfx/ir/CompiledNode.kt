package com.dimalab.storymodengine.client.vfx.ir

import com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind

class CompiledTransform(
    val position: VectorIR,
    val rotation: VectorIR,
    val scale: VectorIR,
) {
    companion object {
        val ONE = VectorIR(ScalarIR.Const(1f), ScalarIR.Const(1f), ScalarIR.Const(1f))
        val IDENTITY = CompiledTransform(VectorIR.ZERO, VectorIR.ZERO, ONE)
    }
}

class CompiledNode(
    val index: Int,
    val parent: Int,
    val kind: VfxObjectKind,
    val name: String,
    val path: String,
    val enabled: Boolean,
    var transform: CompiledTransform,
    val emitterIndex: Int,
    var identity: Boolean,
    val primitive: com.dimalab.storymodengine.client.vfx.render.prim.CompiledPrimitive? = null,
    val beam: com.dimalab.storymodengine.client.vfx.render.prim.CompiledBeam? = null,
    val trail: com.dimalab.storymodengine.client.vfx.render.prim.CompiledTrailObject? = null,
    val model: com.dimalab.storymodengine.client.vfx.render.prim.CompiledModelObject? = null,
    val screen: com.dimalab.storymodengine.client.vfx.render.prim.CompiledScreen? = null,
    val shake: com.dimalab.storymodengine.client.vfx.render.prim.CompiledShake? = null,
    val timeScale: ScalarIR? = null,
    val timeAlpha: ScalarIR? = null,
)

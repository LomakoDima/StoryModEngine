package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.client.model.IrisCompat

enum class VfxPathMode { AUTO, PARTICLES, ENTITIES }

object VfxShaderPath {

    var mode = VfxPathMode.AUTO

    fun entityPath(blend: VfxBlend): Boolean {
        if (blend != VfxBlend.ALPHA) return false
        return when (mode) {
            VfxPathMode.PARTICLES -> false
            VfxPathMode.ENTITIES -> true
            VfxPathMode.AUTO -> IrisCompat.isShaderPackActive()
        }
    }

    fun resolved(): String = when (mode) {
        VfxPathMode.PARTICLES -> "particles"
        VfxPathMode.ENTITIES -> "entities"
        VfxPathMode.AUTO -> if (IrisCompat.isShaderPackActive()) "entities (auto)" else "particles (auto)"
    }

    fun parse(value: String): VfxPathMode? = when (value.lowercase()) {
        "auto" -> VfxPathMode.AUTO
        "particles", "particle" -> VfxPathMode.PARTICLES
        "entities", "entity" -> VfxPathMode.ENTITIES
        else -> null
    }
}

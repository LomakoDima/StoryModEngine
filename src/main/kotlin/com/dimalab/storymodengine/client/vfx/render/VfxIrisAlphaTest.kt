package com.dimalab.storymodengine.client.vfx.render

import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.renderer.ShaderInstance
import java.lang.reflect.Field

object VfxIrisAlphaTest {

    private const val SHADER_CLASS = "net.irisshaders.iris.pipeline.programs.ExtendedShader"
    private const val RELAXED = 0f

    var enabled = true

    private var resolved = false
    private var field: Field? = null

    private fun field(): Field? {
        if (resolved) return field
        resolved = true
        field = try {
            Class.forName(SHADER_CLASS).getDeclaredField("alphaTest").also { it.isAccessible = true }
        } catch (e: Throwable) {
            null
        }
        return field
    }

    fun applies(shader: ShaderInstance?): Boolean {
        if (!enabled || shader == null || VfxShadowPass.active) return false
        if (!com.dimalab.storymodengine.client.model.IrisCompat.isShaderPackActive()) return false
        val target = field() ?: return false
        return target.declaringClass.isInstance(shader)
    }

    fun <T> relaxed(shader: ShaderInstance?, draw: () -> T): T {
        if (!applies(shader)) return draw()
        val target = field!!
        val previous = try {
            target.getFloat(shader)
        } catch (e: Throwable) {
            disable(e)
            return draw()
        }
        try {
            target.setFloat(shader, RELAXED)
        } catch (e: Throwable) {
            disable(e)
            return draw()
        }
        try {
            return draw()
        } finally {
            target.setFloat(shader, previous)
        }
    }

    private fun disable(error: Throwable) {
        enabled = false
        EngineLog.channel("Vfx").warn("Shader pack alpha test threshold unavailable ({}), particles use the shader pack threshold", error.toString())
    }
}

package com.dimalab.storymodengine.client.vfx.debug

import com.dimalab.storymodengine.client.model.IrisCompat
import com.dimalab.storymodengine.client.vfx.VfxEngine
import com.dimalab.storymodengine.client.vfx.render.VfxAtlas
import com.dimalab.storymodengine.client.vfx.render.VfxBloom
import com.dimalab.storymodengine.client.vfx.render.VfxSceneDepth
import com.dimalab.storymodengine.common.logging.EngineLog
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30
import java.util.Locale

object RenderProbe {

    fun collect(): List<String> {
        val minecraft = Minecraft.getInstance()
        val lines = ArrayList<String>()
        val level = minecraft.level
        val player = minecraft.player
        val camera = minecraft.gameRenderer.mainCamera
        val cameraPos = camera.position
        val cameraBlock = BlockPos.containing(cameraPos.x, cameraPos.y, cameraPos.z)
        lines += "screen=${minecraft.screen?.javaClass?.simpleName ?: "нет"} graphics=${minecraft.options.graphicsMode().get()} renderDistance=${minecraft.options.renderDistance().get()}"
        if (player != null) {
            lines += format("player", player.x, player.y, player.z) + " eyeY=${fmt(player.eyeY)} gamemode=${minecraft.gameMode?.playerMode}"
        }
        lines += format("camera", cameraPos.x, cameraPos.y, cameraPos.z) + " detached=${camera.isDetached}"
        if (level != null) {
            val state = level.getBlockState(cameraBlock)
            val block = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(state.block)
            lines += "blockAtCamera=$block solid=${state.isSolidRender(level, cameraBlock)} " +
                "light=${level.getRawBrightness(cameraBlock, 0)} sky=${level.getBrightness(net.minecraft.world.level.LightLayer.SKY, cameraBlock)} " +
                "block=${level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, cameraBlock)}"
            lines += "time=${level.dayTime % 24000L} rain=${fmt(level.getRainLevel(1f).toDouble())} thunder=${fmt(level.getThunderLevel(1f).toDouble())} " +
                "dimension=${level.dimension().location()}"
        }
        val fog = RenderSystem.getShaderFogColor()
        lines += "fog start=${fmt(RenderSystem.getShaderFogStart().toDouble())} end=${fmt(RenderSystem.getShaderFogEnd().toDouble())} " +
            "color=[${fmt(fog[0].toDouble())}, ${fmt(fog[1].toDouble())}, ${fmt(fog[2].toDouble())}, ${fmt(fog[3].toDouble())}]"
        val shaderColor = RenderSystem.getShaderColor()
        lines += "shaderColor=[${fmt(shaderColor[0].toDouble())}, ${fmt(shaderColor[1].toDouble())}, ${fmt(shaderColor[2].toDouble())}, ${fmt(shaderColor[3].toDouble())}]"
        val main = minecraft.mainRenderTarget
        val viewport = IntArray(4)
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport)
        lines += "mainTarget=${main.width}x${main.height} id=${main.frameBufferId} bound=${GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)} " +
            "viewport=${viewport[0]},${viewport[1]} ${viewport[2]}x${viewport[3]} window=${minecraft.window.width}x${minecraft.window.height}"
        lines += "blend=${GL11.glIsEnabled(GL11.GL_BLEND)} depthTest=${GL11.glIsEnabled(GL11.GL_DEPTH_TEST)} " +
            "cull=${GL11.glIsEnabled(GL11.GL_CULL_FACE)} scissor=${GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)} glError=${GL11.glGetError()}"
        lines += "vfx effects=${VfxEngine.activeEffects().size} atlasPages=${VfxAtlas.pages.size} " +
            "bloom=${if (VfxBloom.available()) "on" else "off"} soft=${if (VfxSceneDepth.available()) "on" else "off"} " +
            "shaderPack=${IrisCompat.isShaderPackActive()}"
        lines += "path=${com.dimalab.storymodengine.client.vfx.render.VfxShaderPath.resolved()} " +
            "shadowPass=${if (com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.enabled) "on" else "off"} " +
            "shadowQuads=${com.dimalab.storymodengine.client.vfx.render.VfxShadowPass.lastQuads}"
        return lines
    }

    fun report(): List<String> {
        val lines = collect()
        for (line in lines) EngineLog.channel("Render").info(line)
        return lines
    }

    private fun format(label: String, x: Double, y: Double, z: Double): String =
        String.format(Locale.ROOT, "%s=[%.1f, %.1f, %.1f]", label, x, y, z)

    private fun fmt(value: Double): String = String.format(Locale.ROOT, "%.2f", value)
}

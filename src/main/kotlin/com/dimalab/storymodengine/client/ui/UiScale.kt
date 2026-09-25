package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.fml.loading.FMLPaths
import org.joml.Matrix4f
import java.nio.file.Files
import kotlin.math.roundToInt

object UiScale {

    const val MIN = 0.5f
    const val MAX = 2f
    const val STEP = 0.1f

    var factor by mutableStateOf(1f)
        private set

    private var loaded = false

    @PublishedApi
    internal var bypass = 0

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("ui_scale.json")

    @JvmStatic
    fun current(): Float {
        if (bypass > 0) return 1f
        ensureLoaded()
        return factor
    }

    inline fun <T> unscaled(block: () -> T): T {
        bypass++
        try {
            return block()
        } finally {
            bypass--
        }
    }

    @JvmStatic
    fun pixelsPerUnit(): Float = Minecraft.getInstance().window.guiScale.toFloat() * current()

    fun toEngine(guiValue: Float): Float = guiValue / current()

    fun toGui(engineValue: Float): Float = engineValue * current()

    fun percent(): Int {
        ensureLoaded()
        return (factor * 100f).roundToInt()
    }

    @JvmStatic
    fun increase() = set(percent() / 100f + STEP)

    @JvmStatic
    fun decrease() = set(percent() / 100f - STEP)

    @JvmStatic
    fun reset() = set(1f)

    fun set(value: Float) {
        ensureLoaded()
        val next = ((value.coerceIn(MIN, MAX) * 10f).roundToInt() / 10f)
        if (bypass > 0) return
        if (next == factor) {
            announce()
            return
        }
        factor = next
        save()
        announce()
    }

    private fun announce() {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal("Масштаб UI движка: ${percent()}%"), true)
    }

    inline fun <T> withEngineProjection(block: () -> T): T {
        val scale = current()
        if (scale == 1f) return block()
        val window = Minecraft.getInstance().window
        val previous = Matrix4f(RenderSystem.getProjectionMatrix())
        val sorting = RenderSystem.getVertexSorting()
        val pixels = pixelsPerUnit()
        RenderSystem.setProjectionMatrix(
            Matrix4f().setOrtho(0f, window.width / pixels, window.height / pixels, 0f, 1000f, ForgeHooksClient.getGuiFarPlane()),
            VertexSorting.ORTHOGRAPHIC_Z,
        )
        try {
            return block()
        } finally {
            RenderSystem.setProjectionMatrix(previous, sorting)
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (!Files.exists(file)) return
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            factor = (json.get("scale")?.asFloat ?: 1f).coerceIn(MIN, MAX)
        } catch (e: Exception) {
            EngineLog.channel("Ui").warn("Не удалось прочитать масштаб UI: {}", e.toString())
        }
    }

    private fun save() {
        try {
            Files.createDirectories(file.parent)
            val json = JsonObject()
            json.addProperty("scale", factor)
            Files.writeString(file, json.toString())
        } catch (e: Exception) {
            EngineLog.channel("Ui").warn("Не удалось сохранить масштаб UI: {}", e.toString())
        }
    }
}

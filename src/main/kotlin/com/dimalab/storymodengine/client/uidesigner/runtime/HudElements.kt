package com.dimalab.storymodengine.client.uidesigner.runtime

import com.dimalab.storymodengine.client.uidesigner.model.HudOverride
import com.dimalab.storymodengine.client.uidesigner.model.UiLayouts
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.gui.GuiGraphics
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay

class HudRect(val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx: Float get() = x + w / 2f
    val cy: Float get() = y + h / 2f
}

class HudElement(val overlay: VanillaGuiOverlay, val title: String, val icon: String, val rect: (Float, Float) -> HudRect)

object HudElements {

    val all: List<HudElement> = listOf(
        HudElement(VanillaGuiOverlay.HOTBAR, "Хотбар", "item") { w, h -> HudRect(w / 2f - 91f, h - 23f, 182f, 23f) },
        HudElement(VanillaGuiOverlay.PLAYER_HEALTH, "Здоровье", "npc") { w, h -> HudRect(w / 2f - 91f, h - 40f, 81f, 10f) },
        HudElement(VanillaGuiOverlay.ARMOR_LEVEL, "Броня", "properties") { w, h -> HudRect(w / 2f - 91f, h - 50f, 81f, 10f) },
        HudElement(VanillaGuiOverlay.FOOD_LEVEL, "Голод", "item") { w, h -> HudRect(w / 2f + 10f, h - 40f, 81f, 10f) },
        HudElement(VanillaGuiOverlay.AIR_LEVEL, "Воздух", "objects") { w, h -> HudRect(w / 2f + 10f, h - 50f, 81f, 10f) },
        HudElement(VanillaGuiOverlay.MOUNT_HEALTH, "Здоровье животного", "npc") { w, h -> HudRect(w / 2f + 10f, h - 40f, 81f, 10f) },
        HudElement(VanillaGuiOverlay.EXPERIENCE_BAR, "Опыт", "scale") { w, h -> HudRect(w / 2f - 91f, h - 32f, 182f, 8f) },
        HudElement(VanillaGuiOverlay.JUMP_BAR, "Прыжок лошади", "scale") { w, h -> HudRect(w / 2f - 91f, h - 32f, 182f, 8f) },
        HudElement(VanillaGuiOverlay.ITEM_NAME, "Название предмета", "font") { w, h -> HudRect(w / 2f - 70f, h - 60f, 140f, 10f) },
        HudElement(VanillaGuiOverlay.CROSSHAIR, "Прицел", "focus") { w, h -> HudRect(w / 2f - 8f, h / 2f - 8f, 16f, 16f) },
        HudElement(VanillaGuiOverlay.BOSS_EVENT_PROGRESS, "Полоса босса", "warning") { w, _ -> HudRect(w / 2f - 91f, 2f, 182f, 20f) },
        HudElement(VanillaGuiOverlay.POTION_ICONS, "Эффекты", "shader") { w, _ -> HudRect(w - 130f, 1f, 129f, 52f) },
        HudElement(VanillaGuiOverlay.CHAT_PANEL, "Чат", "dialogue") { _, h -> HudRect(0f, h - 220f, 330f, 184f) },
        HudElement(VanillaGuiOverlay.SCOREBOARD, "Таблица счёта", "list_view") { w, h -> HudRect(w - 110f, h / 2f - 60f, 108f, 120f) },
        HudElement(VanillaGuiOverlay.PLAYER_LIST, "Список игроков", "objects") { w, _ -> HudRect(w / 2f - 150f, 10f, 300f, 110f) },
        HudElement(VanillaGuiOverlay.TITLE_TEXT, "Титры", "font") { w, h -> HudRect(w / 2f - 120f, h / 2f - 40f, 240f, 50f) },
        HudElement(VanillaGuiOverlay.SUBTITLES, "Субтитры", "sound") { w, h -> HudRect(w - 170f, h - 110f, 168f, 70f) },
        HudElement(VanillaGuiOverlay.RECORD_OVERLAY, "Пластинка", "sound") { w, h -> HudRect(w / 2f - 100f, h - 76f, 200f, 10f) },
    )

    fun byId(id: String): HudElement? = all.firstOrNull { it.overlay.id().toString() == id }

    fun transformed(element: HudElement, override: HudOverride?, w: Float, h: Float): HudRect {
        val base = element.rect(w, h)
        if (override == null) return base
        val scale = override.scale
        val cx = base.cx + override.dx
        val cy = base.cy + override.dy
        return HudRect(cx - base.w * scale / 2f, cy - base.h * scale / 2f, base.w * scale, base.h * scale)
    }
}

object HudLayoutRuntime {

    private val pushed = HashSet<String>()

    @JvmStatic
    fun pre(overlayId: String, graphics: GuiGraphics, width: Int, height: Int): Boolean {
        val layout = UiLayouts.hudLayout() ?: return false
        val override = layout.hud[overlayId] ?: return false
        if (override.hidden) return true
        val element = byIdCached(overlayId) ?: return false
        val base = element.rect(width.toFloat(), height.toFloat())
        val pose = graphics.pose()
        pose.pushPose()
        pose.translate((base.cx + override.dx).toDouble(), (base.cy + override.dy).toDouble(), 0.0)
        pose.scale(override.scale, override.scale, 1f)
        pose.translate(-base.cx.toDouble(), -base.cy.toDouble(), 0.0)
        if (override.alpha < 1f) {
            RenderSystem.enableBlend()
            RenderSystem.setShaderColor(1f, 1f, 1f, override.alpha.coerceIn(0f, 1f))
        }
        pushed += overlayId
        return false
    }

    @JvmStatic
    fun post(overlayId: String, graphics: GuiGraphics) {
        if (!pushed.remove(overlayId)) return
        graphics.flush()
        graphics.pose().popPose()
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
    }

    private val cache = HashMap<String, HudElement?>()

    private fun byIdCached(id: String): HudElement? = cache.getOrPut(id) { HudElements.byId(id) }
}

package com.dimalab.storymodengine.client.ui.hud

import com.dimalab.storymodengine.common.StoryModEngine
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.gui.overlay.NamedGuiOverlay
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay

object HudSuppression {

    internal const val OVERLAY_PREFIX = "sme_hud"

    private val rules = LinkedHashMap<String, (ResourceLocation) -> Boolean>()

    fun hideAllExcept(owner: String, keep: Collection<VanillaGuiOverlay>) {
        val ids = keep.mapTo(HashSet()) { it.id() }
        rules[owner] = { it !in ids }
    }

    fun hide(owner: String, hidden: Collection<VanillaGuiOverlay>) {
        val ids = hidden.mapTo(HashSet()) { it.id() }
        rules[owner] = { it in ids }
    }

    fun release(owner: String) {
        rules.remove(owner)
    }

    @JvmStatic
    fun shouldCancel(overlay: NamedGuiOverlay): Boolean {
        if (rules.isEmpty()) {
            return false
        }
        val id = overlay.id()
        if (id.namespace == StoryModEngine.MODID && id.path.startsWith(OVERLAY_PREFIX)) {
            return false
        }
        return rules.values.any { it(id) }
    }
}

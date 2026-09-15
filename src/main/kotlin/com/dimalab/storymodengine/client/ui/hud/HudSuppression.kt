package com.dimalab.storymodengine.client.ui.hud

import com.dimalab.storymodengine.common.StoryModEngine
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.gui.overlay.NamedGuiOverlay
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay

/**
 * Hides GUI overlays on behalf of whoever needs them gone — the dialogue hides chat, a title card hides everything, a
 * held pointer hides the crosshair. Each rule is keyed by its owner, so independent systems never undo each other's
 * hiding: an overlay stays hidden while any owner's rule hides it. The HUD's own overlays are never hidden this way.
 *
 * Rules match by overlay id (`VanillaGuiOverlay.id()`), which exists from the start — unlike `VanillaGuiOverlay.type()`,
 * which is null until Forge registers the overlays.
 */
object HudSuppression {

    internal const val OVERLAY_PREFIX = "sme_hud"

    private val rules = LinkedHashMap<String, (ResourceLocation) -> Boolean>()

    /** Hides every overlay except [keep] — anything a mod adds is hidden too, so nothing unknown leaks through. */
    fun hideAllExcept(owner: String, keep: Collection<VanillaGuiOverlay>) {
        val ids = keep.mapTo(HashSet()) { it.id() }
        rules[owner] = { it !in ids }
    }

    /** Hides exactly [hidden]. */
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

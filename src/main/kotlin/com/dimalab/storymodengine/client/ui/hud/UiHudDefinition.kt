package com.dimalab.storymodengine.client.ui.hud

import androidx.compose.runtime.Composable
import com.dimalab.storymodengine.client.ui.UiScope
import java.util.concurrent.ConcurrentHashMap

enum class UiHudLayer {
    BELOW_HUD,

    HUD,

    ABOVE_HUD,

    TOP,
}

data class UiHudDefinition(
    val id: String,
    val layer: UiHudLayer = UiHudLayer.HUD,
    val order: Int = 0,
    val content: @Composable UiScope.() -> Unit,
)

object UiHudRegistry {

    private val huds = ConcurrentHashMap<String, UiHudDefinition>()

    @JvmStatic
    fun register(definition: UiHudDefinition) {
        huds[definition.id] = definition
    }

    @JvmStatic
    fun get(id: String): UiHudDefinition? = huds[id]
}

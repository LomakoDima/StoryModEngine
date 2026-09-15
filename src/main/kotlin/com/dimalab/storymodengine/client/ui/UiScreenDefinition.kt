package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable

/**
 * What one `@UiScreen`-annotated function returns — a static, compile-time description of a screen,
 * registered once at client startup into [UiScreenRegistry]. Unlike HollowEngine's own
 * `screen(id) { content { ... } } `, this is never runtime-scripted; it's ordinary Kotlin compiled
 * into the mod itself (see the standing decision recorded for this framework: Kotlin only for the
 * UI layer, no embedded runtime scripting host in v1).
 */
data class UiScreenDefinition(
    val id: String,
    val closeOnEscape: Boolean = true,
    val content: @Composable UiScope.() -> Unit,
)

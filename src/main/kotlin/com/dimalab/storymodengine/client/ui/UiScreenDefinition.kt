package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable

data class UiScreenDefinition(
    val id: String,
    val closeOnEscape: Boolean = true,
    val content: @Composable UiScope.() -> Unit,
)

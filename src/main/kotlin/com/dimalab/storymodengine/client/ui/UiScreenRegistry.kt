package com.dimalab.storymodengine.client.ui

import java.util.concurrent.ConcurrentHashMap

object UiScreenRegistry {

    private val screens = ConcurrentHashMap<String, UiScreenDefinition>()

    @JvmStatic
    fun register(definition: UiScreenDefinition) {
        screens[definition.id] = definition
    }

    @JvmStatic
    fun get(id: String): UiScreenDefinition? = screens[id]

    fun all(): List<UiScreenDefinition> = screens.values.sortedBy { it.id }
}

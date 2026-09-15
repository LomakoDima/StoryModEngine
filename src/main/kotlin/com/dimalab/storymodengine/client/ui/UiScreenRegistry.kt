package com.dimalab.storymodengine.client.ui

import java.util.concurrent.ConcurrentHashMap

/** `screenId -> UiScreenDefinition`, populated once at client startup by `UiScreenDiscovery`. Kotlin, not Java, because a [UiScreenDefinition] holds a `@Composable` lambda Java cannot construct. */
object UiScreenRegistry {

    private val screens = ConcurrentHashMap<String, UiScreenDefinition>()

    /** `@JvmStatic` so `UiScreenDiscovery` (Java) can call this as `UiScreenRegistry.register(...)`, not `UiScreenRegistry.INSTANCE.register(...)`. */
    @JvmStatic
    fun register(definition: UiScreenDefinition) {
        screens[definition.id] = definition
    }

    @JvmStatic
    fun get(id: String): UiScreenDefinition? = screens[id]
}

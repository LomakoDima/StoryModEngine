package com.dimalab.storymodengine.client.editor.dock

object DockPresets {

    private const val OBJECTS = "panel:objects"
    private const val PROPERTIES = "panel:properties"
    private const val HISTORY = "panel:history"
    private const val WORLD = "panel:world"
    private const val CONTENT = "panel:content"
    private const val CONSOLE = "panel:console"

    private const val SEQUENCER = "panel:sequencer"

    val builtin: List<String> get() = listOf("Сцена", "Ассеты", "VFX", "Кинематограф", "Скрипты", "Широкий вьюпорт")

    fun defaultTree(): DockNode = build(
        outliner = listOf(OBJECTS),
        details = listOf(PROPERTIES, HISTORY, WORLD),
        bottom = listOf(CONTENT),
    )

    fun build(outliner: List<String>, details: List<String>, bottom: List<String>): DockNode {
        val centre: DockNode = if (bottom.isEmpty()) {
            DockTree.group(listOf(DockTabs.VIEWPORT))
        } else {
            DockTree.split(
                true,
                DockTree.group(listOf(DockTabs.VIEWPORT)) to 0.72f,
                DockTree.group(bottom) to 0.28f,
            )
        }
        val right: DockNode? = when {
            outliner.isEmpty() && details.isEmpty() -> null
            outliner.isEmpty() -> DockTree.group(details)
            details.isEmpty() -> DockTree.group(outliner)
            else -> DockTree.split(
                true,
                DockTree.group(outliner) to 0.42f,
                DockTree.group(details) to 0.58f,
            )
        }
        if (right == null) return centre
        return DockTree.split(false, centre to 0.76f, right to 0.24f)
    }

    fun tree(name: String): DockNode? = when (name) {
        "Сцена" -> defaultTree()
        "Ассеты" -> build(
            outliner = listOf(OBJECTS),
            details = listOf(PROPERTIES, HISTORY, WORLD),
            bottom = listOf(CONTENT, CONSOLE),
        )
        "VFX" -> DockTree.split(
            false,
            DockTree.split(
                true,
                DockTree.group(listOf(DockTabs.VIEWPORT)) to 0.62f,
                DockTree.group(listOf(CONTENT, CONSOLE)) to 0.38f,
            ) to 0.72f,
            DockTree.split(
                true,
                DockTree.group(listOf(OBJECTS)) to 0.35f,
                DockTree.group(listOf(PROPERTIES, WORLD)) to 0.65f,
            ) to 0.28f,
        )
        "Кинематограф" -> DockTree.split(
            false,
            DockTree.split(
                true,
                DockTree.group(listOf(DockTabs.VIEWPORT)) to 0.58f,
                DockTree.group(listOf(SEQUENCER, CONTENT)) to 0.42f,
            ) to 0.76f,
            DockTree.split(
                true,
                DockTree.group(listOf(OBJECTS)) to 0.42f,
                DockTree.group(listOf(PROPERTIES, HISTORY, WORLD)) to 0.58f,
            ) to 0.24f,
        )
        "Скрипты" -> DockTree.split(
            false,
            DockTree.split(
                true,
                DockTree.group(listOf(DockTabs.VIEWPORT)) to 0.45f,
                DockTree.group(listOf(CONSOLE, CONTENT)) to 0.55f,
            ) to 0.72f,
            DockTree.split(
                true,
                DockTree.group(listOf(OBJECTS)) to 0.42f,
                DockTree.group(listOf(PROPERTIES, HISTORY, WORLD)) to 0.58f,
            ) to 0.28f,
        )
        "Широкий вьюпорт" -> collapsedSides()
        else -> EditorLayout.presets[name]?.let { DockTree.fromJson(it) }
    }

    private fun collapsedSides(): DockNode {
        val outliner = DockTree.group(listOf(OBJECTS))
        val details = DockTree.group(listOf(PROPERTIES, HISTORY, WORLD))
        val bottom = DockTree.group(listOf(CONTENT, CONSOLE))
        outliner.collapsed = true
        details.collapsed = true
        bottom.collapsed = true
        return DockTree.split(
            false,
            DockTree.split(
                true,
                DockTree.group(listOf(DockTabs.VIEWPORT)) to 0.9f,
                bottom to 0.1f,
            ) to 0.9f,
            DockTree.split(
                true,
                outliner to 0.5f,
                details to 0.5f,
            ) to 0.1f,
        )
    }

    fun apply(name: String) {
        tree(name)?.let { EditorLayout.applyTree(it) }
    }

    fun saveCurrent(name: String) {
        if (name.isBlank()) return
        EditorLayout.presets[name.trim()] = DockTree.toJson(EditorLayout.root)
        EditorLayout.save()
    }

    fun delete(name: String) {
        EditorLayout.presets.remove(name)
        EditorLayout.save()
    }

    fun rename(from: String, to: String) {
        if (to.isBlank()) return
        val tree = EditorLayout.presets.remove(from) ?: return
        EditorLayout.presets[to.trim()] = tree
        EditorLayout.save()
    }
}

package com.dimalab.storymodengine.client.vfx.definition

enum class VfxObjectKind(val id: String, val title: String, val icon: String) {
    GROUP("group", "Группа", "folder"),
    EMITTER("emitter", "Эмиттер", "particle"),
    PLANE("plane", "Плоскость", "texture"),
    CUBE("cube", "Куб", "block"),
    SPHERE("sphere", "Сфера", "bounds"),
    CYLINDER("cylinder", "Цилиндр", "container"),
    MODEL("model", "Модель", "model"),
    TRAIL("trail", "Шлейф", "curve"),
    BEAM("beam", "Луч", "light"),
    SCREEN("screen", "Эффект экрана", "game_view"),
    SHAKE("shake", "Тряска камеры", "camera");

    val spatial: Boolean get() = this != SCREEN && this != SHAKE

    companion object {
        private val BY_ID = entries.associateBy { it.id }

        fun of(id: String): VfxObjectKind? = BY_ID[id]

        fun names(): String = entries.joinToString { it.id }
    }
}

data class TransformDef(
    val position: VectorDef = VectorDef.ZERO,
    val rotation: VectorDef = VectorDef.ZERO,
    val scale: VectorDef = VectorDef.of(1f, 1f, 1f),
) {
    companion object {
        val IDENTITY = TransformDef()
    }
}

data class NodeDef(
    val kind: VfxObjectKind,
    val name: String,
    val path: String,
    val enabled: Boolean = true,
    val transform: TransformDef = TransformDef.IDENTITY,
    val emitterIndex: Int = -1,
    val children: List<NodeDef> = emptyList(),
    val source: com.google.gson.JsonObject? = null,
    val timeScale: ScalarDef? = null,
    val timeAlpha: ScalarDef? = null,
)

object VfxObjects {

    fun flatten(nodes: List<NodeDef>): List<NodeDef> {
        val out = ArrayList<NodeDef>()
        fun walk(node: NodeDef) {
            out += node
            for (child in node.children) walk(child)
        }
        for (node in nodes) walk(node)
        return out
    }

    fun nodeOfEmitter(nodes: List<NodeDef>, index: Int): NodeDef? =
        flatten(nodes).firstOrNull { it.emitterIndex == index }

    fun legacy(emitters: List<EmitterDef>): List<NodeDef> = emitters.mapIndexed { index, emitter ->
        NodeDef(
            kind = VfxObjectKind.EMITTER,
            name = emitter.name,
            path = "node:${emitter.name}",
            enabled = emitter.enabled,
            emitterIndex = index,
        )
    }
}

package com.dimalab.storymodengine.client.editor.assetedit

import com.google.gson.JsonObject

class DocumentHistory(private val limit: Int = 100) {

    private val undo = ArrayDeque<JsonObject>()
    private val redo = ArrayDeque<JsonObject>()
    private var gesture: JsonObject? = null
    private var mergeKey: String? = null

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun reset() {
        undo.clear()
        redo.clear()
        gesture = null
        mergeKey = null
    }

    fun record(current: JsonObject, merge: String? = null) {
        if (gesture != null) return
        if (merge != null && merge == mergeKey) return
        mergeKey = merge
        undo.addLast(current.deepCopy())
        while (undo.size > limit) undo.removeFirst()
        redo.clear()
    }

    fun beginGesture(current: JsonObject) {
        if (gesture == null) gesture = current.deepCopy()
    }

    fun endGesture(current: JsonObject) {
        val start = gesture ?: return
        gesture = null
        mergeKey = null
        if (start.toString() == current.toString()) return
        undo.addLast(start)
        while (undo.size > limit) undo.removeFirst()
        redo.clear()
    }

    fun undo(current: JsonObject): JsonObject? {
        val previous = undo.removeLastOrNull() ?: return null
        redo.addLast(current.deepCopy())
        mergeKey = null
        return previous
    }

    fun redo(current: JsonObject): JsonObject? {
        val next = redo.removeLastOrNull() ?: return null
        undo.addLast(current.deepCopy())
        mergeKey = null
        return next
    }
}

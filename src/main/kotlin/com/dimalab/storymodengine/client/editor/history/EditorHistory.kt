package com.dimalab.storymodengine.client.editor.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import net.minecraft.world.level.Level
import java.lang.ref.WeakReference

interface EditorCommand {
    val title: String
    val icon: String get() = "undo"
    val mergeKey: String? get() = null
    fun undo()
    fun redo()
    fun merge(next: EditorCommand): Boolean = false
}

class CompositeCommand(override val title: String, override val icon: String = "copy") : EditorCommand {

    val children = ArrayList<EditorCommand>()

    override fun undo() {
        for (child in children.asReversed()) child.undo()
    }

    override fun redo() {
        for (child in children) child.redo()
    }
}

object EditorHistory {

    private const val LIMIT = 200
    private const val MERGE_WINDOW_MILLIS = 1200L

    private val stack = ArrayList<EditorCommand>()
    private var levelRef: WeakReference<Level>? = null
    private var lastPushAt = 0L

    var entries by mutableStateOf<List<EditorCommand>>(emptyList())
        private set
    var position by mutableStateOf(0)
        private set

    val canUndo: Boolean get() = position > 0
    val canRedo: Boolean get() = position < entries.size

    fun undoTitle(): String? = if (canUndo) entries[position - 1].title else null
    fun redoTitle(): String? = if (canRedo) entries[position].title else null

    private fun checkLevel() {
        val level = Minecraft.getInstance().level
        if (levelRef?.get() !== level) {
            levelRef = WeakReference(level)
            stack.clear()
            position = 0
            publish()
        }
    }

    private fun publish() {
        entries = stack.toList()
    }

    fun push(command: EditorCommand) {
        checkLevel()
        while (stack.size > position) stack.removeAt(stack.lastIndex)
        val now = System.currentTimeMillis()
        val top = stack.lastOrNull()
        val key = command.mergeKey
        if (top != null && key != null && top.mergeKey == key && now - lastPushAt < MERGE_WINDOW_MILLIS && top.merge(command)) {
            lastPushAt = now
            publish()
            return
        }
        stack += command
        while (stack.size > LIMIT) stack.removeAt(0)
        position = stack.size
        lastPushAt = now
        publish()
    }

    fun breakMerge() {
        lastPushAt = 0L
    }

    fun undo() {
        checkLevel()
        if (position <= 0) return
        val command = stack[position - 1]
        position--
        lastPushAt = 0L
        run(command, "отменить") { it.undo() }
        EngineLog.channel("Editor").info("Отменено: {}", command.title)
    }

    fun redo() {
        checkLevel()
        if (position >= stack.size) return
        val command = stack[position]
        position++
        lastPushAt = 0L
        run(command, "повторить") { it.redo() }
        EngineLog.channel("Editor").info("Повторено: {}", command.title)
    }

    fun jumpTo(target: Int) {
        checkLevel()
        val clamped = target.coerceIn(0, stack.size)
        while (position > clamped) {
            val command = stack[position - 1]
            position--
            run(command, "отменить") { it.undo() }
        }
        while (position < clamped) {
            val command = stack[position]
            position++
            run(command, "повторить") { it.redo() }
        }
        lastPushAt = 0L
    }

    fun clear() {
        stack.clear()
        position = 0
        publish()
    }

    private fun run(command: EditorCommand, verb: String, block: (EditorCommand) -> Unit) {
        try {
            block(command)
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Не удалось {} «{}»: {}", verb, command.title, e.toString())
        }
    }
}

package com.dimalab.storymodengine.client.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.api.logging.LogLevel
import com.dimalab.storymodengine.common.logging.EngineLogRecord
import com.dimalab.storymodengine.common.logging.EngineLogger
import org.lwjgl.glfw.GLFW

object EditorLogBuffer {

    private const val CAPACITY = 2000

    private val lock = Any()
    private val records = ArrayDeque<EngineLogRecord>()
    private var installed = false

    @Volatile
    var version = 0L
        private set

    @Volatile
    var unseenProblems = 0
        private set

    @JvmStatic
    fun install() {
        if (installed) return
        installed = true
        EngineLogger.addSink { add(it) }
    }

    private fun add(record: EngineLogRecord) {
        synchronized(lock) {
            records.addLast(record)
            while (records.size > CAPACITY) {
                records.removeFirst()
            }
            if (record.level() == LogLevel.WARNING || record.level() == LogLevel.ERROR) {
                unseenProblems++
            }
            version++
        }
    }

    fun snapshot(): List<EngineLogRecord> = synchronized(lock) { records.toList() }

    fun clear() {
        synchronized(lock) {
            records.clear()
            unseenProblems = 0
            version++
        }
    }

    fun markSeen() {
        unseenProblems = 0
    }
}

object EditorSelection {
    var entityId by mutableStateOf<Int?>(null)
}

data class EditorShortcut(val key: Int, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false) {

    val label: String
        get() = buildString {
            if (ctrl) append("Ctrl+")
            if (shift) append("Shift+")
            if (alt) append("Alt+")
            append(keyName(key))
        }

    fun matches(keyCode: Int, modifiers: Int): Boolean =
        keyCode == key &&
            ctrl == ((modifiers and GLFW.GLFW_MOD_CONTROL) != 0) &&
            shift == ((modifiers and GLFW.GLFW_MOD_SHIFT) != 0) &&
            alt == ((modifiers and GLFW.GLFW_MOD_ALT) != 0)

    private fun keyName(key: Int): String = when (key) {
        in GLFW.GLFW_KEY_F1..GLFW.GLFW_KEY_F25 -> "F${key - GLFW.GLFW_KEY_F1 + 1}"
        in GLFW.GLFW_KEY_A..GLFW.GLFW_KEY_Z -> ('A' + (key - GLFW.GLFW_KEY_A)).toString()
        in GLFW.GLFW_KEY_0..GLFW.GLFW_KEY_9 -> ('0' + (key - GLFW.GLFW_KEY_0)).toString()
        GLFW.GLFW_KEY_ESCAPE -> "Esc"
        GLFW.GLFW_KEY_DELETE -> "Del"
        else -> "#$key"
    }
}

class EditorAction(
    val id: String,
    val title: String,
    val category: String,
    val shortcut: EditorShortcut? = null,
    val enabled: () -> Boolean = { true },
    val checked: (() -> Boolean)? = null,
    val run: () -> Unit,
)

object EditorActions {

    private val actions = LinkedHashMap<String, EditorAction>()

    val recent = mutableStateListOf<String>()

    fun register(action: EditorAction) {
        actions[action.id] = action
    }

    fun get(id: String): EditorAction? = actions[id]

    fun all(): List<EditorAction> = actions.values.toList()

    fun execute(action: EditorAction) {
        if (!action.enabled()) return
        recent.remove(action.id)
        recent.add(0, action.id)
        while (recent.size > 8) recent.removeAt(recent.lastIndex)
        action.run()
    }

    fun execute(id: String) {
        get(id)?.let { execute(it) }
    }

    fun dispatchShortcut(keyCode: Int, modifiers: Int): Boolean {
        val action = actions.values.firstOrNull { it.shortcut?.matches(keyCode, modifiers) == true } ?: return false
        execute(action)
        return true
    }
}

enum class EditorDialogKind { ABOUT, SHORTCUTS }

object EditorSession {
    var paletteOpen by mutableStateOf(false)
    var dialog by mutableStateOf<EditorDialogKind?>(null)
    var closeRequest: (() -> Unit)? = null

    fun closeEditor() {
        closeRequest?.invoke()
    }
}

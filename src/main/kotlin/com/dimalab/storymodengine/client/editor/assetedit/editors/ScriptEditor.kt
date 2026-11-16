package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.docs.ScriptDocument
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.code.CodeEditor
import com.dimalab.storymodengine.client.ui.code.CodeEditorState
import com.dimalab.storymodengine.client.ui.code.CodeMarker
import com.dimalab.storymodengine.client.ui.code.SmeHighlighter
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.items
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.scripting.SmeAnalysis
import com.dimalab.storymodengine.common.scripting.diagnostics.Severity
import com.dimalab.storymodengine.common.scripting.diagnostics.SmeDiagnostic
import net.minecraft.client.Minecraft
import java.util.concurrent.CompletableFuture

private const val DEBOUNCE_MILLIS = 300L
private const val STUCK_MILLIS = 8000L
private const val ERROR_COLOR = 0xFFF0524F.toInt()
private const val WARNING_COLOR = 0xFFE0A93B.toInt()

private class ScriptUi(val document: ScriptDocument) {

    val editor = CodeEditorState(document.buffer)
    var result by mutableStateOf<SmeAnalysis.Result?>(null)
    var checking by mutableStateOf(false)
    var syntaxOnly by mutableStateOf(false)

    var symbols: List<com.dimalab.storymodengine.common.scripting.SmeSymbols.Symbol> = emptyList()
        private set
    val intel = ScriptIntel(editor) { symbols }

    private var requestedVersion = -1
    private var startedAt = 0L

    init {
        editor.onFrame = { tick() }
        intel.install()
    }

    fun tick() {
        val buffer = document.buffer
        ScriptNavigation.take(document.entry.id)?.let { (kind, name) ->
            val target = ScriptNavigation.locate(buffer, kind, name)
            if (target != null) editor.jumpTo(target.line, target.col, remember = false)
        }
        val now = System.currentTimeMillis()
        if (checking && now - startedAt < STUCK_MILLIS) return
        val version = buffer.textVersion
        if (version == requestedVersion) return
        if (requestedVersion >= 0 && now - buffer.lastEditMillis < DEBOUNCE_MILLIS) return
        requestedVersion = version
        startedAt = now
        checking = true
        val text = buffer.text()
        val file = document.entry.id.toString()
        val server = Minecraft.getInstance().singleplayerServer
        syntaxOnly = server == null
        val future = if (server != null) {
            CompletableFuture.supplyAsync({ SmeAnalysis.analyze(file, text, true) }, server)
        } else {
            CompletableFuture.supplyAsync({ SmeAnalysis.analyze(file, text, false) }, com.dimalab.storymodengine.client.EditorBackground.EXECUTOR)
        }
        future.whenComplete { analysis, error ->
            Minecraft.getInstance().execute {
                if (requestedVersion != version) {
                    checking = false
                    return@execute
                }
                checking = false
                if (error != null) {
                    EngineLog.channel("Editor").warn("Script check {} failed: {}", file, error.toString())
                    return@execute
                }
                apply(analysis)
            }
        }
    }

    private fun apply(analysis: SmeAnalysis.Result) {
        result = analysis
        val fresh = analysis.symbols()
        symbols = if (analysis.diagnostics().any { it.severity() == Severity.ERROR }) {
            val known = fresh.mapTo(HashSet()) { it.kind() + "|" + it.name() }
            fresh + symbols.filter { it.kind() + "|" + it.name() !in known }
        } else {
            fresh
        }
        val buffer = document.buffer
        editor.markers = analysis.diagnostics().map { diagnostic ->
            val (line, col) = position(diagnostic)
            val text = buffer.line(line)
            CodeMarker(line, col, SmeHighlighter.tokenEnd(text, col), diagnostic.severity() == Severity.ERROR, "[${diagnostic.code()}] ${diagnostic.message()}")
        }
        document.errorCount = analysis.diagnostics().count { it.severity() == Severity.ERROR }
        analysis.crash()?.let { EngineLog.channel("Editor").warn("Analyzer crashed on {}: {}", document.entry.id, it) }
    }

    fun position(diagnostic: SmeDiagnostic): Pair<Int, Int> {
        val buffer = document.buffer
        val line = (diagnostic.pos().line() - 1).coerceIn(0, buffer.lineCount - 1)
        val col = (diagnostic.pos().column() - 1).coerceIn(0, buffer.line(line).length)
        return line to col
    }
}

@Composable
fun rememberScriptParts(document: ScriptDocument): AssetEditorParts {
    if (document.error != null) return AssetEditorParts(viewport = { EmptyHint(document.error ?: "") })
    val ui = remember(document) { ScriptUi(document) }
    return AssetEditorParts(
        actions = {
            BigToolButton("undo", "Отменить", "Отменить правку (Ctrl+Z)", enabled = document.buffer.version >= 0 && document.buffer.canUndo) {
                document.buffer.undo()
            }
            BigToolButton("redo", "Повторить", "Повторить правку (Ctrl+Y)", enabled = document.buffer.version >= 0 && document.buffer.canRedo) {
                document.buffer.redo()
            }
            BigToolButton("copy", "Копировать", "Скопировать весь сценарий") {
                Minecraft.getInstance().keyboardHandler.clipboard = document.buffer.text()
            }
        },
        header = { ScriptHeader(ui) },
        viewport = { CodeEditor(ui.editor) },
        left = { ScriptOutline(ui) },
        leftTitle = "Структура",
        bottom = { ScriptProblems(ui) },
        bottomTitle = "Проблемы",
    )
}

@Composable
fun ScriptCodePane(document: ScriptDocument) {
    val ui = remember(document) { ScriptUi(document) }
    val colors = LocalUiTheme.current.colors
    com.dimalab.storymodengine.client.ui.Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(4f, 2f)
                .gap(4f)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(colors.surfaceRaised),
        ) { ScriptHeader(ui) }
        Box(modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) { CodeEditor(ui.editor) }
        val problems = ui.result?.diagnostics().orEmpty()
        if (problems.isNotEmpty()) {
            Box(modifier = Modifier.width(UiLength.Percent(100f)).height(UiLength.Px(84f)).background(colors.surface)) { ScriptProblems(ui) }
        }
    }
}

@Composable
private fun ScriptHeader(ui: ScriptUi) {
    val colors = LocalUiTheme.current.colors
    val buffer = ui.document.buffer
    buffer.version
    val diagnostics = ui.result?.diagnostics().orEmpty()
    val errors = diagnostics.count { it.severity() == Severity.ERROR }
    val warnings = diagnostics.size - errors
    Icon("error", 10f, if (errors > 0) ERROR_COLOR else colors.textDisabled)
    HeaderLabel(errors.toString())
    Icon("warning", 10f, if (warnings > 0) WARNING_COLOR else colors.textDisabled)
    HeaderLabel(warnings.toString())
    HeaderLabel(
        when {
            ui.checking -> "проверка…"
            ui.result == null -> ""
            errors == 0 && warnings == 0 -> "ошибок нет"
            else -> ""
        },
    )
    if (ui.syntaxOnly) HeaderLabel("только синтаксис (не одиночная игра)")
    Box(modifier = Modifier.grow(1f))
    HeaderLabel("Стр ${buffer.caretLine + 1}, Стб ${buffer.caretCol + 1}")
    if (buffer.hasSelection) HeaderLabel("выделено ${buffer.selectedText().length}")
    HeaderLabel("${buffer.lineCount} строк · .sme · UTF-8")
}

@Composable
private fun ScriptProblems(ui: ScriptUi) {
    val colors = LocalUiTheme.current.colors
    val diagnostics = ui.result?.diagnostics().orEmpty()
    if (diagnostics.isEmpty()) {
        EmptyHint(if (ui.result == null) "Проверка…" else "Проблем не найдено")
        return
    }
    LazyColumn(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(2f)) {
        items(diagnostics, key = { "${it.pos().line()}:${it.pos().column()}:${it.code()}:${it.message()}" }) { diagnostic ->
            val error = diagnostic.severity() == Severity.ERROR
            val (line, col) = ui.position(diagnostic)
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(4f, 2f)
                    .gap(6f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(withAlpha(colors.accent, 0x30)) }
                    .onClick { ui.editor.jumpTo(line, col) },
            ) {
                Icon(if (error) "error" else "warning", 10f, if (error) ERROR_COLOR else WARNING_COLOR)
                Text(
                    diagnostic.message(),
                    modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY, colors.text),
                )
                Text(diagnostic.code(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted))
                Text(
                    "${line + 1}:${col + 1}",
                    modifier = Modifier.width(UiLength.Px(44f)).textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
            }
        }
    }
}

@Composable
private fun ScriptOutline(ui: ScriptUi) {
    val colors = LocalUiTheme.current.colors
    val declarations = ui.result?.declarations().orEmpty()
    if (declarations.isEmpty()) {
        EmptyHint(if (ui.result == null) "Проверка…" else "Нет объявлений")
        return
    }
    LazyColumn(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(2f)) {
        items(declarations, key = { "${it.kind()}:${it.name()}:${it.line()}" }) { declaration ->
            Row(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(4f + declaration.depth() * 10f, 2f, 4f, 2f)
                    .gap(5f)
                    .alignItems(UiAlign.START, UiAlign.CENTER)
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(withAlpha(colors.accent, 0x30)) }
                    .onClick { ui.editor.jumpTo(declaration.line() - 1, 0) },
            ) {
                Icon(outlineIcon(declaration.kind()), 10f, colors.accentHover)
                Text(
                    declaration.name() ?: "?",
                    modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS).textStyle(UiTextRole.BODY, colors.text),
                )
                Text(declaration.kind(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textDisabled))
            }
        }
    }
}

private fun outlineIcon(kind: String): String = when (kind) {
    "story" -> "script"
    "dialogue" -> "dialogue"
    "quest" -> "quest"
    "trigger", "on" -> "trigger"
    "npc" -> "npc"
    "shop" -> "shop"
    "trade" -> "trade"
    "container" -> "container"
    "sequence" -> "sequencer"
    else -> "file"
}

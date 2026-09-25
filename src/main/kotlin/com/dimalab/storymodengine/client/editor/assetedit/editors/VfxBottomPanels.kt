package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.editor.assetedit.vfx.VfxTree
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.CurveEditor
import com.dimalab.storymodengine.client.ui.GradientEditor
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCanvas
import com.dimalab.storymodengine.client.ui.UiCurveKey
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiGradientStop
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPlaced
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.shrink
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.width
import com.google.gson.JsonArray
import com.dimalab.storymodengine.client.ui.SeqGroup
import com.dimalab.storymodengine.client.ui.SeqInterp
import com.dimalab.storymodengine.client.ui.SeqKeyframe
import com.dimalab.storymodengine.client.ui.SeqSpan
import com.dimalab.storymodengine.client.ui.SeqTrack
import com.dimalab.storymodengine.client.ui.Sequencer
import com.dimalab.storymodengine.client.ui.SequencerPlayback
import com.dimalab.storymodengine.client.ui.rememberSequencerState
import com.google.gson.JsonObject
import java.util.Locale

@Composable
fun VfxBottomPanel(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(3f).padding(4f)) {
        SegmentedControl(
            options = listOf("Секвенсер", "Кривая", "Профайлер"),
            selected = state.bottomTab,
            onSelect = { state.bottomTab = it },
            segmentWidth = 62f,
        )
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).scrollable(vertical = true)) {
            when (state.bottomTab) {
                0 -> TimelinePanel(document, state)
                1 -> CurvePanel(document, state)
                else -> ProfilerPanel(document, state)
            }
        }
    }
}

@Composable
private fun TimelinePanel(document: VfxDocument, state: VfxEditorState) {
    val scene = state.scene
    val sequencer = rememberSequencerState()
    val emitters = VfxTree.emitterList(document.root)
    val duration = scene.duration.coerceAtLeast(0.1f)
    val groups = buildVfxGroups(emitters, duration)
    Sequencer(
        groups = groups,
        duration = duration,
        time = scene.time,
        state = sequencer,
        playback = SequencerPlayback(
            playing = scene.playing,
            onPlayPause = { scene.playing = !scene.playing },
            onStep = { direction -> if (direction > 0) scene.stepOnce() else scene.seek((scene.time - 1f / 60f).coerceAtLeast(0f)) },
        ),
        onSeek = { value -> scene.seek(value) },
        onSelectTrack = { id ->
            val emitterName = id.substringBefore('/')
            emitters.indexOfFirst { VfxTree.name(it) == emitterName }.takeIf { it >= 0 }?.let { state.selectedEmitter = it }
        },
        onMoveKeys = { moves ->
            for ((trackId, index, value) in moves) moveVfxKey(document, emitters, trackId, index, value)
            document.edited()
        },
        onEditKey = { trackId, index, keyTime, value ->
            editVfxKey(document, emitters, trackId, index, keyTime, value)
            document.edited()
        },
        onAddKey = { trackId, keyTime ->
            addVfxKey(document, emitters, trackId, keyTime)
            document.edited()
        },
        onDeleteKeys = { refs ->
            for (ref in refs.sortedByDescending { it.index }) deleteVfxKey(document, emitters, ref.trackId, ref.index)
            document.edited()
        },
        onInterp = { refs, interp ->
            for (ref in refs) setVfxInterp(document, emitters, ref.trackId, ref.index, interp)
            document.edited()
        },
    )
}

private val VFX_PALETTE = intArrayOf(
    0xFF6BD68A.toInt(), 0xFF8FB8FF.toInt(), 0xFFFFC46B.toInt(), 0xFFE08FD6.toInt(), 0xFF6BD6D6.toInt(), 0xFFD6A06B.toInt(),
)

private fun buildVfxGroups(emitters: List<JsonObject>, duration: Float): List<SeqGroup> {
    val groups = ArrayList<SeqGroup>()
    for ((index, emitter) in emitters.withIndex()) {
        val name = VfxTree.name(emitter)
        val color = VFX_PALETTE[index % VFX_PALETTE.size]
        val delay = VfxTree.number(emitter, "delay", 0.0).toFloat()
        val length = VfxTree.number(emitter, "duration", 1.0).toFloat()
        val loop = VfxTree.bool(emitter, "loop", false)
        val muted = !VfxTree.bool(emitter, "enabled", true)
        val bursts = ArrayList<SeqKeyframe>()
        val burstArray = VfxTree.spawn(emitter).get("bursts")?.takeIf { it.isJsonArray }?.asJsonArray
        if (burstArray != null) {
            for (burstIndex in 0 until burstArray.size()) {
                val burst = burstArray.get(burstIndex).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                bursts += SeqKeyframe(delay + VfxTree.number(burst, "time", 0.0).toFloat(), 0f, SeqInterp.CONSTANT)
            }
        }
        val tracks = ArrayList<SeqTrack>()
        tracks += SeqTrack(
            id = name,
            label = "Жизнь",
            color = color,
            spans = listOf(SeqSpan(delay, if (loop) duration else delay + length, if (loop) "цикл" else "")),
            keys = bursts,
            editable = true,
            muted = muted,
        )
        for (module in VfxTree.moduleList(emitter)) {
            val keys = curveKeys(module) ?: continue
            val type = VfxTree.moduleType(module)
            tracks += SeqTrack(
                id = "$name/$type",
                label = type,
                color = color,
                keys = keys,
                curve = true,
                editable = true,
                muted = muted,
            )
        }
        groups += SeqGroup(name, name, tracks, color, muted)
    }
    return groups
}

private fun easeOf(name: String?): SeqInterp = when (name) {
    null -> SeqInterp.AUTO
    "linear" -> SeqInterp.LINEAR
    "step" -> SeqInterp.CONSTANT
    else -> SeqInterp.USER
}

private fun easeName(interp: SeqInterp): String? = when (interp) {
    SeqInterp.LINEAR -> "linear"
    SeqInterp.CONSTANT -> "step"
    SeqInterp.AUTO -> null
    else -> "in_out_quad"
}

private fun curveKeys(module: JsonObject): List<SeqKeyframe>? {
    val array = module.get("curve")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
    val keys = ArrayList<SeqKeyframe>()
    for (index in 0 until array.size()) {
        val entry = array.get(index).takeIf { it.isJsonArray }?.asJsonArray ?: continue
        if (entry.size() < 2) continue
        val ease = if (entry.size() > 2) entry.get(2).asString else null
        keys += SeqKeyframe(entry.get(0).asFloat, entry.get(1).asFloat, easeOf(ease))
    }
    return keys.ifEmpty { null }
}

private fun curveArray(document: VfxDocument, emitters: List<JsonObject>, trackId: String): JsonArray? {
    val emitterName = trackId.substringBefore('/')
    val moduleType = trackId.substringAfter('/', "")
    if (moduleType.isEmpty()) return null
    val emitter = emitters.firstOrNull { VfxTree.name(it) == emitterName } ?: return null
    val module = VfxTree.moduleList(emitter).firstOrNull { VfxTree.moduleType(it) == moduleType } ?: return null
    return module.get("curve")?.takeIf { it.isJsonArray }?.asJsonArray
}

private fun burstArray(emitters: List<JsonObject>, trackId: String): Pair<JsonArray, Float>? {
    if (trackId.contains('/')) return null
    val emitter = emitters.firstOrNull { VfxTree.name(it) == trackId } ?: return null
    val array = VfxTree.spawn(emitter).get("bursts")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
    return array to VfxTree.number(emitter, "delay", 0.0).toFloat()
}

private fun writeKey(array: JsonArray, index: Int, time: Float, value: Float, ease: String?) {
    val entry = JsonArray()
    entry.add(VfxTree.trim(time.toDouble()))
    entry.add(VfxTree.trim(value.toDouble()))
    if (ease != null) entry.add(ease)
    array.set(index, entry)
}

private fun keyAt(array: JsonArray, index: Int): Triple<Float, Float, String?>? {
    val entry = array.get(index).takeIf { it.isJsonArray }?.asJsonArray ?: return null
    if (entry.size() < 2) return null
    return Triple(entry.get(0).asFloat, entry.get(1).asFloat, if (entry.size() > 2) entry.get(2).asString else null)
}

private fun moveVfxKey(document: VfxDocument, emitters: List<JsonObject>, trackId: String, index: Int, time: Float) {
    val bursts = burstArray(emitters, trackId)
    if (bursts != null) {
        val burst = bursts.first.get(index)?.takeIf { it.isJsonObject }?.asJsonObject ?: return
        VfxTree.putNumber(burst, "time", (time - bursts.second).coerceAtLeast(0f).toDouble())
        return
    }
    val array = curveArray(document, emitters, trackId) ?: return
    if (index !in 0 until array.size()) return
    val existing = keyAt(array, index) ?: return
    writeKey(array, index, time.coerceIn(0f, 1f), existing.second, existing.third)
}

private fun editVfxKey(document: VfxDocument, emitters: List<JsonObject>, trackId: String, index: Int, time: Float, value: Float) {
    val array = curveArray(document, emitters, trackId) ?: return
    if (index !in 0 until array.size()) return
    val existing = keyAt(array, index) ?: return
    writeKey(array, index, time.coerceIn(0f, 1f), value, existing.third)
}

private fun addVfxKey(document: VfxDocument, emitters: List<JsonObject>, trackId: String, time: Float) {
    val bursts = burstArray(emitters, trackId)
    if (bursts != null) {
        val burst = JsonObject()
        VfxTree.putNumber(burst, "time", (time - bursts.second).coerceAtLeast(0f).toDouble())
        VfxTree.putNumber(burst, "count", 10.0)
        bursts.first.add(burst)
        return
    }
    val array = curveArray(document, emitters, trackId) ?: return
    val entry = JsonArray()
    entry.add(VfxTree.trim(time.coerceIn(0f, 1f).toDouble()))
    entry.add(VfxTree.trim(1.0))
    array.add(entry)
}

private fun deleteVfxKey(document: VfxDocument, emitters: List<JsonObject>, trackId: String, index: Int) {
    val bursts = burstArray(emitters, trackId)
    if (bursts != null) {
        if (index in 0 until bursts.first.size()) VfxTree.removeAt(bursts.first, index)
        return
    }
    val array = curveArray(document, emitters, trackId) ?: return
    if (index in 0 until array.size() && array.size() > 2) VfxTree.removeAt(array, index)
}

private fun setVfxInterp(document: VfxDocument, emitters: List<JsonObject>, trackId: String, index: Int, interp: SeqInterp) {
    val array = curveArray(document, emitters, trackId) ?: return
    if (index !in 0 until array.size()) return
    val existing = keyAt(array, index) ?: return
    writeKey(array, index, existing.first, existing.second, easeName(interp))
}

@Composable
private fun CurvePanel(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val owner = state.curveOwner
    if (owner == null) {
        Text("Откройте кривую или градиент из стека справа", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        return
    }
    val key = state.curveKey
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
        Text("Поле: $key", modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
        if (state.curveIsGradient) {
            GradientEditor(readGradient(owner, key), { stops ->
                writeGradient(owner, key, stops)
                document.edited()
            })
        } else {
            CurveEditor(readCurve(owner, key), { keys ->
                writeCurve(owner, key, keys)
                document.edited()
            })
        }
    }
}

@Composable
private fun ProfilerPanel(document: VfxDocument, state: VfxEditorState) {
    val colors = LocalUiTheme.current.colors
    val scene = state.scene
    val total = scene.particleCount
    val budget = VfxTree.number(document.root, "max", 4000.0).toInt().coerceAtLeast(1)
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(8f)) {
            Stat("Частиц", "$total / $budget", if (total > budget) colors.danger else colors.text)
            Stat("Пик", scene.peakParticles.toString(), colors.text)
            Stat("Симуляция", "${format(scene.simulationMillis)} мс", if (scene.simulationMillis > 1f) colors.danger else colors.text)
            Stat("Вершин", VfxPreviewVertices().toString(), colors.text)
            Stat("Драв-коллов", VfxPreviewDrawCalls().toString(), colors.text)
            Stat("Овердро", "×${format(VfxPreviewCoverage())}", if (VfxPreviewCoverage() > 6f) colors.danger else colors.text)
        }
        for (stats in scene.emitterStats) {
            val fraction = if (stats.max > 0) stats.particles / stats.max.toFloat() else 0f
            Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f)) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Text(
                        stats.name,
                        modifier = Modifier.width(UiLength.Px(90f)).textStyle(UiTextRole.CAPTION)
                            .foreground(if (stats.muted) colors.textMuted else colors.text)
                            .textOverflow(UiTextOverflow.ELLIPSIS),
                    )
                    Text("${stats.particles} / ${stats.max}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).width(UiLength.Px(70f)))
                    Text("пик ${stats.peak}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).width(UiLength.Px(56f)))
                    Text("экран ×${format(stats.screenCoverage)}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).grow(1f))
                }
                Canvas(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Px(5f)).background(0xFF13161B.toInt())) {
                    val color = when {
                        fraction >= 0.99f -> 0xFFE5534B.toInt()
                        fraction > 0.75f -> 0xFFF0B84A.toInt()
                        else -> colors.accent
                    }
                    rect(0f, 0f, width * fraction.coerceIn(0f, 1f), height, color, radius = 2f)
                }
            }
        }
        for (warning in warnings(document, state)) {
            Text(warning, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(0xFFF0B84A.toInt()))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Int) {
    val colors = LocalUiTheme.current.colors
    Column(modifier = Modifier.gap(1f).shrink(false)) {
        Text(label, modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
        Text(value, modifier = Modifier.textStyle(UiTextRole.BODY).foreground(color))
    }
}

private fun warnings(document: VfxDocument, state: VfxEditorState): List<String> {
    val result = ArrayList<String>()
    val scene = state.scene
    for (stats in scene.emitterStats) {
        if (stats.max > 0 && stats.particles >= stats.max) result += "«${stats.name}» упёрся в лимит ${stats.max} — частицы не рождаются"
        if (stats.screenCoverage > 4f) result += "«${stats.name}» перерисовывает экран ×${format(stats.screenCoverage)} — уменьшите размер или количество"
    }
    if (scene.simulationMillis > 1.5f) result += "Симуляция дороже 1.5 мс на шаг — это заметно на 144 fps"
    if (document.compileError != null) result += "Эффект не компилируется, показан последний рабочий вариант"
    return result
}

private fun readCurve(owner: JsonObject, key: String): List<UiCurveKey> {
    val array = VfxFields.curveKeys(owner.get(key)) ?: return listOf(UiCurveKey(0f, 1f), UiCurveKey(1f, 0f))
    val result = ArrayList<UiCurveKey>(array.size())
    for (element in array) {
        if (!element.isJsonArray) continue
        val item = element.asJsonArray
        if (item.size() < 2) continue
        result += UiCurveKey(item.get(0).asFloat, item.get(1).asFloat, if (item.size() > 2) item.get(2).asString else null)
    }
    return if (result.isEmpty()) listOf(UiCurveKey(0f, 1f), UiCurveKey(1f, 0f)) else result
}

private fun writeCurve(owner: JsonObject, key: String, keys: List<UiCurveKey>) {
    val array = JsonArray()
    for (item in keys) {
        val entry = JsonArray()
        entry.add(VfxTree.trim(item.t.toDouble()))
        entry.add(VfxTree.trim(item.v.toDouble()))
        if (item.ease != null && item.ease != "linear") entry.add(item.ease)
        array.add(entry)
    }
    val existing = owner.get(key)
    if (existing != null && existing.isJsonObject && existing.asJsonObject.has("curve")) {
        existing.asJsonObject.add("curve", array)
    } else {
        owner.add(key, array)
    }
}

private fun readGradient(owner: JsonObject, key: String): List<UiGradientStop> {
    val array = owner.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
        ?: return listOf(UiGradientStop(0f, 0xFFFFFFFF.toInt()), UiGradientStop(1f, 0xFF202020.toInt()))
    val result = ArrayList<UiGradientStop>(array.size())
    for (element in array) {
        if (!element.isJsonArray) continue
        val item = element.asJsonArray
        if (item.size() < 2) continue
        val color = VfxFields.parseHex(item.get(1).asString) ?: 0xFFFFFFFF.toInt()
        result += UiGradientStop(item.get(0).asFloat, color)
    }
    return if (result.isEmpty()) listOf(UiGradientStop(0f, 0xFFFFFFFF.toInt()), UiGradientStop(1f, 0xFF202020.toInt())) else result
}

private fun writeGradient(owner: JsonObject, key: String, stops: List<UiGradientStop>) {
    val array = JsonArray()
    for (stop in stops) {
        val entry = JsonArray()
        entry.add(VfxTree.trim(stop.t.toDouble()))
        entry.add(VfxFields.hexOf(stop.color))
        array.add(entry)
    }
    owner.add(key, array)
}

private fun VfxPreviewVertices(): Int = com.dimalab.storymodengine.client.vfx.preview.VfxPreviewRenderer.lastVertices

private fun VfxPreviewDrawCalls(): Int = com.dimalab.storymodengine.client.vfx.preview.VfxPreviewRenderer.lastDrawCalls

private fun VfxPreviewCoverage(): Float = com.dimalab.storymodengine.client.vfx.preview.VfxPreviewRenderer.lastCoverage

private fun format(value: Float): String = String.format(Locale.ROOT, "%.2f", value)

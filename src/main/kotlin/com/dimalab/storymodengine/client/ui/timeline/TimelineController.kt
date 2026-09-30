package com.dimalab.storymodengine.client.ui.timeline

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class KeySelection(val property: AnimProperty, val channel: Int, val key: Keyframe) {
    val token: String get() = "${property.id}|$channel|${System.identityHashCode(key)}"
}

enum class SequencerView { KEYS, CURVES }

class GraphCurve(val property: AnimProperty, val channel: Int, val curve: ChannelCurve)

private class CopiedKey(val property: String, val channel: Int, val offset: Float, val key: Keyframe)

class TimelineController {

    val groups = mutableStateListOf<TrackGroup>()

    var currentTime by mutableStateOf(0f)
        private set
    var playing by mutableStateOf(false)
    var workAreaEnd by mutableStateOf(3f)
    var loop by mutableStateOf(true)
    var snap by mutableStateOf(0f)
    var pixelsPerSecond by mutableStateOf(120f)
    var scroll by mutableStateOf(0f)
    var selectedProperty by mutableStateOf<String?>(null)
    var view by mutableStateOf(SequencerView.KEYS)
    var graphLower by mutableStateOf(-1f)
    var graphUpper by mutableStateOf(1f)
    var selectedClipId by mutableStateOf<String?>(null)
    var laneWidth = 320f
    var graphHeight = 200f

    val selection = mutableStateListOf<KeySelection>()

    private val clipboard = ArrayList<CopiedKey>()
    private var graphFramed = false

    var onChanged: (() -> Unit)? = null
    var onTimeChanged: ((Float) -> Unit)? = null
    var onHideProperty: ((AnimProperty) -> Unit)? = null
    var onHideGroup: ((TrackGroup) -> Unit)? = null
    var onClipChanged: ((ClipLane, TrackClip) -> Unit)? = null
    var onClipAdd: ((ClipLane, Float) -> Unit)? = null
    var onClipRemove: ((ClipLane, TrackClip) -> Unit)? = null
    var onClipDuplicate: ((ClipLane, TrackClip) -> Unit)? = null

    fun listedGroups(): List<TrackGroup> = groups.filter { it.listed }

    fun listedProperties(group: TrackGroup): List<AnimProperty> = group.properties.filter { it.listed }

    fun allProperties(): List<AnimProperty> = groups.flatMap { it.properties }

    fun property(id: String): AnimProperty? = allProperties().firstOrNull { it.id == id }

    fun groupOf(property: AnimProperty): TrackGroup? = groups.firstOrNull { property in it.properties }

    fun seek(time: Float) {
        val value = snapped(time).coerceIn(0f, workAreaEnd)
        if (abs(value - currentTime) < 1e-5f) return
        currentTime = value
        onTimeChanged?.invoke(value)
    }

    fun followPlayhead(time: Float) {
        currentTime = time.coerceIn(0f, workAreaEnd)
    }

    fun snapped(value: Float): Float = if (snap <= 0f) value else (value / snap).roundToInt() * snap

    fun clearSelection() = selection.clear()

    fun isSelected(property: AnimProperty, channel: Int, key: Keyframe): Boolean =
        selection.any { it.property === property && it.channel == channel && it.key === key }

    fun select(property: AnimProperty, channel: Int, key: Keyframe, additive: Boolean) {
        selectedClipId = null
        if (!additive) selection.clear()
        val existing = selection.indexOfFirst { it.property === property && it.channel == channel && it.key === key }
        if (existing >= 0) {
            if (additive) selection.removeAt(existing)
            return
        }
        selection.add(KeySelection(property, channel, key))
    }

    fun selectAll(entries: List<KeySelection>, additive: Boolean) {
        selectedClipId = null
        if (!additive) selection.clear()
        for (entry in entries) {
            if (!isSelected(entry.property, entry.channel, entry.key)) selection.add(entry)
        }
    }

    fun addKey(property: AnimProperty, channel: Int, time: Float): Keyframe? {
        val curve = property.curves.getOrNull(channel) ?: return null
        val at = snapped(time).coerceIn(0f, workAreaEnd)
        val existing = curve.keyAt(at)
        if (existing != null) return existing
        val value = curve.spec.normalize(curve.valueAt(at, property.defaultOf(channel)))
        val key = Keyframe(at, value, defaultInterpolation(curve))
        curve.keyframes.add(key)
        curve.sort()
        property.listed = true
        groupOf(property)?.listed = true
        onChanged?.invoke()
        return key
    }

    fun removeKeys(keys: List<KeySelection>) {
        if (keys.isEmpty()) return
        for (entry in keys) {
            entry.property.curves.getOrNull(entry.channel)?.keyframes?.remove(entry.key)
        }
        selection.clear()
        onChanged?.invoke()
    }

    fun moveSelection(deltaTime: Float) {
        if (selection.isEmpty()) return
        for (entry in selection) {
            entry.key.time = snapped(entry.key.time + deltaTime).coerceIn(0f, workAreaEnd)
        }
        resortSelection()
        onChanged?.invoke()
    }

    fun placeSelection(origins: Map<KeySelection, Pair<Float, Float>>, deltaTime: Float, deltaValue: Float) {
        if (origins.isEmpty()) return
        for ((entry, origin) in origins) {
            val curve = entry.property.curves.getOrNull(entry.channel) ?: continue
            entry.key.time = snapped(origin.first + deltaTime).coerceIn(0f, workAreaEnd)
            if (curve.spec.supportsCurve) entry.key.value = curve.spec.normalize(origin.second + deltaValue)
        }
        resortSelection()
        onChanged?.invoke()
    }

    private fun resortSelection() {
        selection.map { it.property to it.channel }.distinct().forEach { (property, channel) ->
            property.curves.getOrNull(channel)?.sort()
        }
    }

    fun nudge(steps: Int) {
        if (selection.isEmpty()) return
        val step = if (snap > 0f) snap else 1f / 20f
        moveSelection(step * steps)
    }

    fun setKeyTime(entry: KeySelection, time: Float) {
        entry.key.time = snapped(time).coerceIn(0f, workAreaEnd)
        entry.property.curves.getOrNull(entry.channel)?.sort()
        onChanged?.invoke()
    }

    fun setKeyValue(entry: KeySelection, value: Float) {
        val curve = entry.property.curves.getOrNull(entry.channel) ?: return
        entry.key.value = curve.spec.normalize(value)
        onChanged?.invoke()
    }

    fun setInterpolation(keys: List<KeySelection>, interpolation: KeyInterpolation) {
        if (keys.isEmpty()) return
        keys.forEach { it.key.interpolation = interpolation }
        onChanged?.invoke()
    }

    fun setHandleMode(keys: List<KeySelection>, mode: HandleMode) {
        if (keys.isEmpty()) return
        keys.forEach { bake(it, mode) }
        keys.forEach { it.key.handleMode = mode }
        onChanged?.invoke()
    }

    private fun bake(entry: KeySelection, mode: HandleMode) {
        if (entry.key.handleMode != HandleMode.AUTO || mode == HandleMode.AUTO) return
        val curve = entry.property.curves.getOrNull(entry.channel) ?: return
        val index = curve.keyframes.indexOf(entry.key)
        if (index < 0) return
        val incoming = curve.incomingOf(index)
        val outgoing = curve.outgoingOf(index)
        entry.key.incoming = incoming
        entry.key.outgoing = outgoing
    }

    fun setTangent(entry: KeySelection, incoming: Boolean, time: Float, value: Float, keepLength: Boolean = false, single: Boolean = false) {
        val key = entry.key
        if (key.handleMode == HandleMode.AUTO) {
            bake(entry, HandleMode.MIRRORED)
            key.handleMode = HandleMode.MIRRORED
        }
        if (single) key.handleMode = HandleMode.FREE
        var dt = if (incoming) time.coerceAtMost(-0.001f) else time.coerceAtLeast(0.001f)
        var dv = value
        if (keepLength) {
            val old = if (incoming) key.incoming else key.outgoing
            val length = hypot(old.time, old.value)
            val current = hypot(dt, dv)
            if (current > 1e-6f && length > 1e-6f) {
                dt *= length / current
                dv *= length / current
                dt = if (incoming) dt.coerceAtMost(-0.001f) else dt.coerceAtLeast(0.001f)
            }
        }
        if (incoming) key.incoming = KeyTangent(dt, dv) else key.outgoing = KeyTangent(dt, dv)
        val other = if (incoming) key.outgoing else key.incoming
        when (key.handleMode) {
            HandleMode.MIRRORED -> {
                val mirrored = KeyTangent(-dt, -dv)
                if (incoming) key.outgoing = mirrored else key.incoming = mirrored
            }
            HandleMode.ALIGNED -> {
                val length = hypot(other.time, other.value)
                val own = hypot(dt, dv)
                if (own > 1e-6f) {
                    val scale = length / own
                    val aligned = KeyTangent(-dt * scale, -dv * scale)
                    if (incoming) key.outgoing = aligned else key.incoming = aligned
                }
            }
            else -> Unit
        }
        onChanged?.invoke()
    }

    fun smoothSelection() {
        if (selection.isEmpty()) return
        for (entry in selection) {
            entry.key.handleMode = HandleMode.AUTO
            if (entry.property.curves.getOrNull(entry.channel)?.spec?.supportsCurve == true) {
                entry.key.interpolation = KeyInterpolation.BEZIER
            }
        }
        onChanged?.invoke()
    }

    fun applyPreset(preset: EasePreset, keys: List<KeySelection> = selection.toList()) {
        if (keys.isEmpty()) return
        for (entry in keys) {
            val curve = entry.property.curves.getOrNull(entry.channel) ?: continue
            val index = curve.keyframes.indexOf(entry.key)
            if (index < 0) continue
            val start = entry.key
            if (preset.interpolation != KeyInterpolation.BEZIER || !curve.spec.supportsCurve) {
                start.interpolation = if (curve.spec.supportsCurve) preset.interpolation else KeyInterpolation.CONSTANT
                continue
            }
            val end = curve.keyframes.getOrNull(index + 1) ?: continue
            val span = end.time - start.time
            if (span <= 1e-5f) continue
            val delta = end.value - start.value
            val startIncoming = if (start.handleMode == HandleMode.AUTO) curve.incomingOf(index) else start.incoming
            val endOutgoing = if (end.handleMode == HandleMode.AUTO) curve.outgoingOf(index + 1) else end.outgoing
            start.interpolation = KeyInterpolation.BEZIER
            start.handleMode = HandleMode.FREE
            start.incoming = startIncoming
            start.outgoing = KeyTangent(preset.x1 * span, preset.y1 * delta)
            end.handleMode = HandleMode.FREE
            end.outgoing = endOutgoing
            end.incoming = KeyTangent((preset.x2 - 1f) * span, (preset.y2 - 1f) * delta)
        }
        onChanged?.invoke()
    }

    fun copySelection() {
        if (selection.isEmpty()) return
        val origin = selection.minOf { it.key.time }
        clipboard.clear()
        for (entry in selection) {
            clipboard += CopiedKey(entry.property.id, entry.channel, entry.key.time - origin, entry.key.copy())
        }
    }

    fun cutSelection() {
        if (selection.isEmpty()) return
        copySelection()
        removeKeys(selection.toList())
    }

    fun hasClipboard(): Boolean = clipboard.isNotEmpty()

    fun paste(at: Float = currentTime) {
        if (clipboard.isEmpty()) return
        val pasted = ArrayList<KeySelection>()
        for (copied in clipboard) {
            val property = property(copied.property) ?: continue
            val curve = property.curves.getOrNull(copied.channel) ?: continue
            val time = snapped(at + copied.offset).coerceIn(0f, workAreaEnd)
            curve.keyAt(time)?.let { curve.keyframes.remove(it) }
            val key = copied.key.copy(time)
            curve.keyframes.add(key)
            curve.sort()
            property.listed = true
            pasted += KeySelection(property, copied.channel, key)
        }
        selection.clear()
        selection.addAll(pasted)
        onChanged?.invoke()
    }

    fun duplicateSelection() {
        if (selection.isEmpty()) return
        val last = selection.maxOf { it.key.time }
        copySelection()
        val step = if (snap > 0f) snap else 1f / 20f
        paste(if (currentTime > last) currentTime else last + step)
    }

    fun neighbourKeyTime(direction: Int): Float? {
        val times = keyTimes()
        return if (direction > 0) times.firstOrNull { it > currentTime + 1e-4f } else times.lastOrNull { it < currentTime - 1e-4f }
    }

    private fun keyTimes(): List<Float> = listedGroups()
        .flatMap { listedProperties(it) }
        .flatMap { property -> property.curves.flatMap { curve -> curve.keyframes.map { it.time } } }
        .distinct()
        .sorted()

    fun graphCurves(): List<GraphCurve> {
        val chosen = selectedProperty?.let { property(it) }
        val properties = if (chosen != null) listOf(chosen) else listedGroups().flatMap { listedProperties(it) }.filter { it.hasKeys }
        val result = ArrayList<GraphCurve>()
        for (property in properties) {
            for ((index, curve) in property.curves.withIndex()) {
                if (!curve.visible || !curve.spec.supportsCurve) continue
                result += GraphCurve(property, index, curve)
            }
        }
        return result
    }

    fun ensureGraphFramed() {
        if (graphFramed) return
        frameGraph(false)
    }

    fun frameGraph(selectionOnly: Boolean) {
        graphFramed = true
        val values = ArrayList<Float>()
        val times = ArrayList<Float>()
        if (selectionOnly && selection.isNotEmpty()) {
            for (entry in selection) {
                values += entry.key.value
                times += entry.key.time
            }
        } else {
            for (graph in graphCurves()) {
                for (key in graph.curve.keyframes) {
                    values += key.value
                    times += key.time
                }
                if (graph.curve.keyframes.size > 1) {
                    val first = graph.curve.keyframes.first().time
                    val last = graph.curve.keyframes.last().time
                    for (step in 0..32) {
                        values += graph.curve.valueAt(first + (last - first) * step / 32f, graph.property.defaultOf(graph.channel))
                    }
                }
            }
        }
        if (values.isEmpty()) {
            graphLower = -1f
            graphUpper = 1f
            return
        }
        var lower = values.min()
        var upper = values.max()
        if (upper - lower < 1e-3f) {
            lower -= 0.5f
            upper += 0.5f
        }
        val pad = (upper - lower) * 0.12f
        graphLower = lower - pad
        graphUpper = upper + pad
        if (times.size >= 2) frameTime(times.min(), times.max())
    }

    fun frameTime(from: Float, to: Float) {
        val axis = 34f
        val span = (to - from).coerceAtLeast(0.2f)
        pixelsPerSecond = ((laneWidth - axis) / (span * 1.15f)).coerceIn(6f, 4000f)
        scroll = (from - span * 0.075f).coerceAtLeast(0f)
    }

    fun frameAll() {
        if (view == SequencerView.CURVES) {
            frameGraph(selection.isNotEmpty())
            return
        }
        if (selection.isNotEmpty()) {
            frameTime(selection.minOf { it.key.time }, selection.maxOf { it.key.time })
            return
        }
        pixelsPerSecond = ((laneWidth - 34f) / workAreaEnd.coerceAtLeast(0.05f)).coerceIn(6f, 4000f)
        scroll = 0f
    }

    fun zoomGraph(factor: Float, pivot: Float) {
        val scale = factor.coerceIn(0.1f, 10f)
        val lower = pivot + (graphLower - pivot) * scale
        val upper = pivot + (graphUpper - pivot) * scale
        if (upper - lower < 1e-4f || upper - lower > 1e8f) return
        graphLower = lower
        graphUpper = upper
    }

    fun panGraph(delta: Float) {
        graphLower += delta
        graphUpper += delta
    }

    fun toggleView() {
        view = if (view == SequencerView.KEYS) SequencerView.CURVES else SequencerView.KEYS
        if (view == SequencerView.CURVES) frameGraph(false)
    }

    fun lanes(): List<ClipLane> = groups.flatMap { it.lanes }

    fun selectedClip(): Pair<ClipLane, TrackClip>? {
        val id = selectedClipId ?: return null
        for (lane in lanes()) {
            lane.clips.firstOrNull { it.id == id }?.let { return lane to it }
        }
        return null
    }

    fun selectClip(clip: TrackClip?) {
        selectedClipId = clip?.id
        if (clip != null) selection.clear()
    }

    fun moveClip(lane: ClipLane, clip: TrackClip, start: Float) {
        val value = snapped(start).coerceIn(0f, max(0f, workAreaEnd - min(clip.duration, workAreaEnd)))
        if (abs(value - clip.start) < 1e-5f) return
        clip.start = value
        onClipChanged?.invoke(lane, clip)
    }

    fun resizeClip(lane: ClipLane, clip: TrackClip, start: Float, duration: Float) {
        val minimum = if (snap > 0f) snap else 1f / 20f
        val newStart = snapped(start).coerceIn(0f, workAreaEnd)
        val newDuration = snapped(duration).coerceAtLeast(minimum)
        if (abs(newStart - clip.start) < 1e-5f && abs(newDuration - clip.duration) < 1e-5f) return
        clip.start = newStart
        clip.duration = newDuration
        onClipChanged?.invoke(lane, clip)
    }

    fun removeSelectedClip(): Boolean {
        val (lane, clip) = selectedClip() ?: return false
        selectedClipId = null
        onClipRemove?.invoke(lane, clip)
        return true
    }

    fun hide(property: AnimProperty) {
        property.listed = false
        selection.removeAll { it.property === property }
        onHideProperty?.invoke(property)
    }

    fun hide(group: TrackGroup) {
        group.listed = false
        selection.removeAll { groupOf(it.property) === group }
        onHideGroup?.invoke(group)
    }

    fun clear() {
        groups.clear()
        selection.clear()
        selectedProperty = null
    }

    private fun defaultInterpolation(curve: ChannelCurve): KeyInterpolation =
        if (curve.spec.sampling == ChannelSampling.DISCRETE) KeyInterpolation.CONSTANT else KeyInterpolation.BEZIER
}

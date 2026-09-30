package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.dimalab.storymodengine.client.editor.assetedit.docs.VfxDocument
import com.dimalab.storymodengine.client.ui.timeline.AnimProperty
import com.dimalab.storymodengine.client.ui.timeline.ChannelCurve
import com.dimalab.storymodengine.client.ui.timeline.ColorPropertyType
import com.dimalab.storymodengine.client.ui.timeline.FloatPropertyType
import com.dimalab.storymodengine.client.ui.timeline.HandleMode
import com.dimalab.storymodengine.client.ui.timeline.KeyInterpolation
import com.dimalab.storymodengine.client.ui.timeline.KeyTangent
import com.dimalab.storymodengine.client.ui.timeline.Keyframe
import com.dimalab.storymodengine.client.ui.timeline.PropertyType
import com.dimalab.storymodengine.client.ui.timeline.RotationPropertyType
import com.dimalab.storymodengine.client.ui.timeline.TimelineController
import com.dimalab.storymodengine.client.ui.timeline.TogglePropertyType
import com.dimalab.storymodengine.client.ui.timeline.TrackGroup
import com.dimalab.storymodengine.client.ui.timeline.TrackSpan
import com.dimalab.storymodengine.client.ui.timeline.VectorPropertyType
import com.dimalab.storymodengine.client.vfx.definition.VfxAnimatable
import com.dimalab.storymodengine.client.vfx.definition.VfxAnimatableKind
import com.dimalab.storymodengine.client.vfx.definition.VfxAnimatables
import com.dimalab.storymodengine.client.vfx.definition.VfxNode
import com.dimalab.storymodengine.client.vfx.definition.VfxNodeKind
import com.dimalab.storymodengine.client.vfx.definition.VfxNodes
import com.google.gson.JsonArray
import com.google.gson.JsonObject

private val GROUP_PALETTE = intArrayOf(
    0xFF6BD68A.toInt(), 0xFF8FB8FF.toInt(), 0xFFFFC46B.toInt(), 0xFFE08FD6.toInt(), 0xFF6BD6D6.toInt(), 0xFFD6A06B.toInt(),
)

class VfxSession(private val document: VfxDocument) {

    val timeline = TimelineController()

    private val pinned = LinkedHashSet<String>()
    private val hidden = HashSet<String>()
    private val touched = LinkedHashSet<String>()

    private var suppress = false
    private var builtFor = -1
    private var signature: List<Any> = emptyList()

    init {
        timeline.onChanged = {
            commit()
            applyListing()
        }
        timeline.onHideProperty = { property -> hide(property.id) }
        timeline.onHideGroup = { group -> hideGroup(group) }
    }

    fun sync() {
        if (builtFor == document.revision) return
        builtFor = document.revision
        val next = signatureOf()
        if (next == signature && timeline.groups.isNotEmpty()) return
        load()
    }

    fun load() {
        suppress = true
        timeline.clear()
        val root = document.root
        val stored = storedTracks(root)
        timeline.workAreaEnd = timelineBlock(root)?.get("duration")?.asFloat?.coerceAtLeast(0.1f) ?: 3f
        timeline.loop = timelineBlock(root)?.get("loop")?.asBoolean ?: true
        var index = 0
        for (node in VfxNodes.walk(root)) {
            val animatables = VfxAnimatables.forNode(node)
            val structural = node.kind == VfxNodeKind.EFFECT || node.kind == VfxNodeKind.EMITTER
            if (animatables.isEmpty() && !structural) continue
            val group = TrackGroup(node.id, groupLabel(node), GROUP_PALETTE[index % GROUP_PALETTE.size])
            index++
            describe(root, node, group)
            for (animatable in animatables) {
                val property = AnimProperty(
                    propertyId(node.id, animatable.property),
                    animatable.label,
                    typeOf(animatable),
                    animatable.read(),
                )
                stored["${node.id}|${animatable.property}"]?.let { fill(property, it) }
                group.properties.add(property)
            }
            timeline.groups.add(group)
        }
        signature = signatureOf()
        builtFor = document.revision
        suppress = false
        applyListing()
    }

    fun focus(nodeId: String, property: String) {
        val id = propertyId(nodeId, property)
        touched += nodeId
        pinned += id
        hidden -= id
        applyListing()
    }

    fun touch(nodeId: String) {
        if (touched.add(nodeId)) applyListing()
    }

    fun isPinned(nodeId: String, property: String): Boolean {
        val id = propertyId(nodeId, property)
        return id in pinned || timeline.property(id)?.hasKeys == true
    }

    fun toggle(nodeId: String, property: String) {
        if (isPinned(nodeId, property)) hide(propertyId(nodeId, property)) else focus(nodeId, property)
    }

    private fun hide(id: String) {
        pinned -= id
        hidden += id
        applyListing()
    }

    private fun hideGroup(group: TrackGroup) {
        touched -= group.id
        group.properties.forEach {
            pinned -= it.id
            hidden += it.id
        }
        applyListing()
    }

    fun applyListing() {
        for (group in timeline.groups) {
            for (property in group.properties) {
                property.listed = property.id !in hidden && (property.hasKeys || property.id in pinned)
            }
            group.listed = group.structural || group.id in touched || group.properties.any { it.listed }
        }
    }

    private fun describe(root: JsonObject, node: VfxNode, group: TrackGroup) {
        when (node.kind) {
            VfxNodeKind.EFFECT -> {
                group.structural = true
                val emitters = VfxTree.emitterList(root)
                val longest = emitters.maxOfOrNull { spanOf(it).second } ?: 0f
                group.span = TrackSpan(0f, longest.coerceAtLeast(0.1f), false)
                group.caption = "${emitters.size} эмиттер(ов) · ${fmt(longest)} с"
            }
            VfxNodeKind.EMITTER -> {
                val json = VfxTree.emitterList(root).firstOrNull { VfxTree.name(it) == node.label } ?: return
                val (start, end) = spanOf(json)
                val loop = json.get("loop")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
                group.structural = true
                group.span = TrackSpan(start, end, loop)
                group.markers = burstsOf(json, start)
                val rate = json.get("spawn")?.takeIf { it.isJsonObject }?.asJsonObject?.get("rate")
                group.caption = buildString {
                    append(fmt(start)).append("–").append(fmt(end)).append(" с")
                    if (loop) append(" · цикл")
                    if (rate != null) append(" · ").append(rate.toString().trim('"')).append("/с")
                    if (group.markers.isNotEmpty()) append(" · ").append(group.markers.size).append(" залп(ов)")
                }
            }
            else -> Unit
        }
    }

    private fun spanOf(emitter: JsonObject): Pair<Float, Float> {
        val delay = emitter.get("delay")?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0f
        val duration = emitter.get("duration")?.takeIf { it.isJsonPrimitive }?.asFloat ?: 1f
        var end = delay + duration
        for (time in burstsOf(emitter, delay)) end = maxOf(end, time)
        return delay to end
    }

    private fun burstsOf(emitter: JsonObject, delay: Float): List<Float> {
        val spawn = emitter.get("spawn")?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyList()
        val result = ArrayList<Float>()
        if (spawn.has("burst")) result += delay
        val bursts = spawn.get("bursts")?.takeIf { it.isJsonArray }?.asJsonArray ?: return result
        for (element in bursts) {
            val entry = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val time = entry.get("time")?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0f
            val cycles = (entry.get("cycles")?.takeIf { it.isJsonPrimitive }?.asInt ?: 1).coerceIn(1, 64)
            val interval = entry.get("interval")?.takeIf { it.isJsonPrimitive }?.asFloat ?: 0f
            for (cycle in 0 until cycles) result += delay + time + interval * cycle
        }
        return result
    }

    private fun fmt(value: Float): String = String.format(java.util.Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

    fun commit() {
        if (suppress) return
        val tracks = JsonArray()
        for (group in timeline.groups) {
            for (property in group.properties) {
                if (!property.hasKeys) continue
                val curves = JsonArray()
                for ((channel, curve) in property.curves.withIndex()) {
                    if (curve.keyframes.isEmpty()) continue
                    val entry = JsonObject()
                    entry.addProperty("channel", channel)
                    entry.addProperty("visible", curve.visible)
                    val keys = JsonArray()
                    for ((keyIndex, key) in curve.keyframes.withIndex()) keys.add(storeKey(curve, keyIndex, key))
                    entry.add("keys", keys)
                    curves.add(entry)
                }
                if (curves.size() == 0) continue
                val track = JsonObject()
                track.addProperty("node", nodeOf(property.id))
                track.addProperty("property", animatableOf(property.id))
                track.add("curves", curves)
                tracks.add(track)
            }
        }
        val block = JsonObject()
        block.addProperty("duration", timeline.workAreaEnd)
        block.addProperty("loop", timeline.loop)
        block.add("tracks", tracks)
        val existing = timelineBlock(document.root)
        if (existing != null && existing == block) return
        suppress = true
        document.root.add("timeline", block)
        document.edited()
        builtFor = document.revision
        suppress = false
    }

    private fun storeKey(curve: ChannelCurve, index: Int, key: Keyframe): JsonObject {
        val json = JsonObject()
        json.addProperty("t", key.time)
        json.addProperty("v", key.value)
        json.addProperty(
            "i",
            when (key.interpolation) {
                KeyInterpolation.CONSTANT -> "constant"
                KeyInterpolation.LINEAR -> "linear"
                KeyInterpolation.BEZIER -> "bezier"
            },
        )
        if (key.interpolation == KeyInterpolation.BEZIER) {
            val incoming = curve.incomingOf(index)
            val outgoing = curve.outgoingOf(index)
            json.addProperty("it", incoming.time)
            json.addProperty("iv", incoming.value)
            json.addProperty("ot", outgoing.time)
            json.addProperty("ov", outgoing.value)
        }
        return json
    }

    private fun fill(property: AnimProperty, track: JsonObject) {
        val curves = track.get("curves")?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        for (index in 0 until curves.size()) {
            val stored = curves.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val channel = stored.get("channel")?.asInt ?: 0
            val curve: ChannelCurve = property.curves.getOrNull(channel) ?: continue
            curve.visible = stored.get("visible")?.asBoolean ?: true
            val keys = stored.get("keys")?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            for (keyIndex in 0 until keys.size()) {
                val key = keys.get(keyIndex).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val hasHandles = key.has("it") || key.has("ot")
                curve.keyframes.add(
                    Keyframe(
                        time = key.get("t")?.asFloat ?: 0f,
                        value = key.get("v")?.asFloat ?: 0f,
                        interpolation = when (key.get("i")?.takeIf { it.isJsonPrimitive }?.asString) {
                            "constant" -> KeyInterpolation.CONSTANT
                            "linear" -> KeyInterpolation.LINEAR
                            else -> KeyInterpolation.BEZIER
                        },
                        handleMode = if (hasHandles) HandleMode.FREE else HandleMode.AUTO,
                        incoming = KeyTangent(key.get("it")?.asFloat ?: -0.1f, key.get("iv")?.asFloat ?: 0f),
                        outgoing = KeyTangent(key.get("ot")?.asFloat ?: 0.1f, key.get("ov")?.asFloat ?: 0f),
                    ),
                )
            }
            curve.sort()
        }
    }

    private fun storedTracks(root: JsonObject): Map<String, JsonObject> {
        val block = timelineBlock(root) ?: return emptyMap()
        val array = block.get("tracks")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyMap()
        val map = HashMap<String, JsonObject>()
        for (index in 0 until array.size()) {
            val entry = array.get(index).takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val node = entry.get("node")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            val property = entry.get("property")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
            map["$node|$property"] = entry
        }
        return map
    }

    private fun timelineBlock(root: JsonObject): JsonObject? =
        root.get("timeline")?.takeIf { it.isJsonObject }?.asJsonObject

    private fun groupLabel(node: VfxNode): String = when (node.kind) {
        VfxNodeKind.EFFECT -> "Эффект"
        VfxNodeKind.EMITTER -> node.label
        else -> "${VfxNodes.emitterOf(node.id).orEmpty()} · ${node.label}"
    }

    private fun typeOf(animatable: VfxAnimatable): PropertyType = when (animatable.kind) {
        VfxAnimatableKind.TOGGLE -> TogglePropertyType(animatable.title)
        VfxAnimatableKind.FLOAT -> FloatPropertyType(animatable.title, animatable.min, animatable.max)
        VfxAnimatableKind.VEC3 -> VectorPropertyType()
        VfxAnimatableKind.ROTATION -> RotationPropertyType()
        VfxAnimatableKind.COLOR -> ColorPropertyType()
    }

    private fun signatureOf(): List<Any> = VfxNodes.walk(document.root).map { node ->
        Triple(node.id, node.label, VfxAnimatables.forNode(node).map { it.property })
    }

    private fun propertyId(node: String, property: String) = "$node|$property"

    private fun nodeOf(id: String): String = id.substringBefore('|')

    private fun animatableOf(id: String): String = id.substringAfter('|')
}

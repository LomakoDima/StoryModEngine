package com.dimalab.storymodengine.client.editor.assetedit.vfx

import com.google.gson.JsonArray
import com.google.gson.JsonObject

class VfxSubLink(val parent: JsonObject, val parentName: String, val rule: JsonObject, val trigger: String)

object VfxSubEmitters {

    const val KEY = "sub_emitters"

    val TRIGGERS: Map<String, String> = linkedMapOf(
        "death" to "При смерти частицы",
        "birth" to "При рождении частицы",
        "collision" to "При столкновении",
        "over_time" to "Постоянно, в секунду",
        "over_distance" to "По пути, на блок",
    )

    val SHORT: Map<String, String> = mapOf(
        "death" to "смерть",
        "birth" to "рождение",
        "collision" to "столкновение",
        "over_time" to "постоянно",
        "over_distance" to "по пути",
    )

    val ORIENT: Map<String, String> = linkedMapOf(
        "world" to "Как в мире",
        "velocity" to "По полёту родителя",
        "reverse" to "Против полёта",
    )

    val INHERIT: List<Pair<String, String>> = listOf(
        "velocity" to "Скорость",
        "color" to "Цвет",
        "size" to "Размер",
        "alpha" to "Прозрачность",
        "rotation" to "Поворот",
        "lifetime" to "Не дольше родителя",
    )

    fun countLabel(trigger: String): String = when (trigger) {
        "over_time" -> "Частиц в секунду"
        "over_distance" -> "Частиц на блок пути"
        else -> "Частиц за раз"
    }

    fun continuous(trigger: String): Boolean = trigger == "over_time" || trigger == "over_distance"

    fun rules(emitter: JsonObject): JsonArray = VfxTree.array(emitter, KEY)

    fun ruleList(emitter: JsonObject): List<JsonObject> =
        emitter.get(KEY)?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.takeIf { item -> item.isJsonObject }?.asJsonObject } ?: emptyList()

    fun trigger(rule: JsonObject): String = VfxTree.string(rule, "on", "death")

    fun target(rule: JsonObject): String = VfxTree.string(rule, "emitter", "")

    fun enabled(rule: JsonObject): Boolean = VfxTree.bool(rule, "enabled", true)

    fun parentsOf(root: JsonObject, name: String): List<VfxSubLink> {
        val out = ArrayList<VfxSubLink>()
        for (emitter in VfxTree.emitterList(root)) {
            for (rule in ruleList(emitter)) {
                if (target(rule) == name && enabled(rule)) out += VfxSubLink(emitter, VfxTree.name(emitter), rule, trigger(rule))
            }
        }
        return out
    }

    fun isTarget(root: JsonObject, name: String): Boolean = parentsOf(root, name).isNotEmpty()

    fun spawnsItself(emitter: JsonObject): Boolean =
        VfxTree.objOrNull(emitter, "spawn")?.let { VfxTree.bool(it, "self", false) } ?: false

    fun addRule(emitter: JsonObject, trigger: String, target: String): JsonObject {
        val rule = JsonObject()
        rule.addProperty("on", trigger)
        if (target.isNotEmpty()) rule.addProperty("emitter", target)
        rule.addProperty("count", defaultCount(trigger))
        rules(emitter).add(rule)
        return rule
    }

    fun defaultCount(trigger: String): Int = when (trigger) {
        "over_time" -> 30
        "over_distance" -> 4
        "death" -> 20
        else -> 3
    }

    fun renameTarget(root: JsonObject, old: String, name: String) {
        for (emitter in VfxTree.emitterList(root)) {
            for (rule in ruleList(emitter)) if (target(rule) == old) rule.addProperty("emitter", name)
        }
    }

    fun dropTarget(root: JsonObject, name: String): Int {
        var removed = 0
        for (emitter in VfxTree.emitterList(root)) {
            val array = emitter.get(KEY)?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            var index = array.size() - 1
            while (index >= 0) {
                val rule = array.get(index).takeIf { it.isJsonObject }?.asJsonObject
                if (rule != null && target(rule) == name) {
                    array.remove(index)
                    removed++
                }
                index--
            }
            if (array.size() == 0) emitter.remove(KEY)
        }
        return removed
    }

    fun relink(emitter: JsonObject, renamed: Map<String, String>) {
        for (rule in ruleList(emitter)) renamed[target(rule)]?.let { rule.addProperty("emitter", it) }
    }

    fun legacyCount(root: JsonObject): Int {
        var count = root.get("events")?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 0
        for (emitter in VfxTree.emitterList(root)) {
            count += VfxTree.moduleList(emitter).count { VfxTree.moduleType(it) == "sub_emitter" }
        }
        return count
    }

    fun migrate(root: JsonObject): Boolean {
        var changed = false
        val emitters = VfxTree.emitterList(root)
        for (emitter in emitters) {
            val modules = emitter.get("modules")?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            var index = 0
            while (index < modules.size()) {
                val module = modules.get(index).takeIf { it.isJsonObject }?.asJsonObject
                if (module == null || VfxTree.moduleType(module) != "sub_emitter") {
                    index++
                    continue
                }
                modules.remove(index)
                changed = true
                val target = VfxTree.string(module, "emitter", "")
                val enabled = VfxTree.bool(module, "enabled", true)
                val inherit = module.get("inherit")?.takeIf { it.isJsonPrimitive }?.asDouble ?: 0.0
                val burst = module.get("burst")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
                if (burst > 0) {
                    val rule = addRule(emitter, "birth", target)
                    rule.addProperty("count", burst)
                    legacyFlags(rule, enabled, inherit)
                }
                val rate = module.get("rate")
                val silent = rate == null || (rate.isJsonPrimitive && rate.asJsonPrimitive.isNumber && rate.asDouble == 0.0)
                if (!silent) {
                    val rule = addRule(emitter, "over_time", target)
                    rule.add("count", rate!!.deepCopy())
                    rule.addProperty("max_per_step", module.get("max_per_step")?.takeIf { it.isJsonPrimitive }?.asInt ?: 4)
                    module.get("spacing")?.takeIf { it.isJsonPrimitive && it.asDouble > 0.0 }?.let { rule.add("spacing", it.deepCopy()) }
                    legacyFlags(rule, enabled, inherit)
                }
            }
            if (modules.size() == 0) emitter.remove("modules")
        }
        val events = root.get("events")?.takeIf { it.isJsonArray }?.asJsonArray
        if (events != null) {
            for (element in events) {
                val event = element.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val source = emitters.firstOrNull { VfxTree.name(it) == VfxTree.string(event, "emitter", "") } ?: continue
                val trigger = when (VfxTree.string(event, "on", "death")) {
                    "spawn", "birth" -> "birth"
                    "collide", "collision" -> "collision"
                    else -> "death"
                }
                val rule = addRule(source, trigger, VfxTree.string(event, "spawn", ""))
                event.get("effect")?.takeIf { it.isJsonPrimitive }?.let { rule.add("effect", it.deepCopy()) }
                event.get("count")?.let { rule.add("count", it.deepCopy()) } ?: rule.addProperty("count", 1)
                event.get("chance")?.takeIf { it.isJsonPrimitive }?.let { rule.add("chance", it.deepCopy()) }
                rule.addProperty("limit", event.get("limit")?.takeIf { it.isJsonPrimitive }?.asInt ?: 64)
                val inherit = event.get("inherit_velocity")?.takeIf { it.isJsonPrimitive }?.asDouble ?: 0.0
                legacyFlags(rule, true, inherit)
            }
            root.remove("events")
            changed = true
        }
        return changed
    }

    private fun legacyFlags(rule: JsonObject, enabled: Boolean, inheritVelocity: Double) {
        if (!enabled) rule.addProperty("enabled", false)
        if (inheritVelocity != 0.0) VfxTree.obj(rule, "inherit").addProperty("velocity", VfxTree.trim(inheritVelocity))
    }

    fun summary(link: VfxSubLink): String {
        val count = link.rule.get("count")?.let { if (it.isJsonPrimitive) VfxTree.trim(it.asDouble).toString() else "…" } ?: "1"
        val unit = when (link.trigger) {
            "over_time" -> "$count/с"
            "over_distance" -> "$count/блок"
            else -> "$count шт."
        }
        return "из «${link.parentName}» · ${SHORT[link.trigger] ?: link.trigger}, $unit"
    }
}

class VfxTreeEntry(val row: VfxObjectRow, val depth: Int, val badge: String?)

object VfxSubTree {

    fun arrange(root: JsonObject, rows: List<VfxObjectRow>): List<VfxTreeEntry> {
        val parentOf = HashMap<VfxObjectRow, VfxObjectRow>()
        val badge = HashMap<VfxObjectRow, String>()
        for (row in rows) {
            if (row.kind != com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.EMITTER) continue
            val links = VfxSubEmitters.parentsOf(root, row.name).filter { it.parent !== row.json }
            if (links.isEmpty()) continue
            badge[row] = "саб · " + links.map { VfxSubEmitters.SHORT[it.trigger] ?: it.trigger }.distinct().joinToString(", ")
            val parent = rows.firstOrNull { it.json === links.first().parent } ?: continue
            if (parent.owner !== row.owner) continue
            var walk: VfxObjectRow? = parent
            var loops = false
            while (walk != null) {
                if (walk === row) {
                    loops = true
                    break
                }
                walk = parentOf[walk]
            }
            if (!loops) parentOf[row] = parent
        }
        val children = HashMap<VfxObjectRow, MutableList<VfxObjectRow>>()
        for (row in rows) parentOf[row]?.let { children.getOrPut(it) { ArrayList() } += row }
        val out = ArrayList<VfxTreeEntry>(rows.size)
        val placed = HashSet<VfxObjectRow>()
        fun place(row: VfxObjectRow, depth: Int) {
            if (!placed.add(row)) return
            out += VfxTreeEntry(row, depth, badge[row])
            for (child in children[row] ?: emptyList<VfxObjectRow>()) place(child, depth + 1)
        }
        for (row in rows) if (row !in parentOf) place(row, row.depth)
        for (row in rows) if (row !in placed) place(row, row.depth)
        return out
    }
}

class VfxTimelineSlot(val emitter: Int, val link: VfxSubLink?, val nested: Boolean)

object VfxSubTimeline {

    fun order(root: JsonObject, emitters: List<JsonObject>): List<VfxTimelineSlot> {
        val parentOf = IntArray(emitters.size) { -1 }
        val links = arrayOfNulls<VfxSubLink>(emitters.size)
        emitters.forEachIndexed { index, emitter ->
            val link = VfxSubEmitters.parentsOf(root, VfxTree.name(emitter)).firstOrNull { it.parent !== emitter } ?: return@forEachIndexed
            links[index] = link
            val parent = emitters.indexOfFirst { it === link.parent }
            if (parent < 0) return@forEachIndexed
            var walk = parent
            var loops = false
            while (walk >= 0) {
                if (walk == index) {
                    loops = true
                    break
                }
                walk = parentOf[walk]
            }
            if (!loops) parentOf[index] = parent
        }
        val out = ArrayList<VfxTimelineSlot>(emitters.size)
        val placed = BooleanArray(emitters.size)
        fun place(index: Int) {
            if (placed[index]) return
            placed[index] = true
            out += VfxTimelineSlot(index, links[index], parentOf[index] >= 0)
            for (child in emitters.indices) if (parentOf[child] == index) place(child)
        }
        for (index in emitters.indices) if (parentOf[index] < 0) place(index)
        for (index in emitters.indices) place(index)
        return out
    }

    fun cycleStarts(emitter: JsonObject, until: Float): List<Float> {
        val delay = VfxTimelineOps.delay(emitter)
        val duration = VfxTimelineOps.duration(emitter)
        if (!VfxTimelineOps.loop(emitter) || duration <= 0f) return listOf(delay)
        val count = VfxTree.number(emitter, "loop_count", 0.0).toInt()
        val pause = loopPause(emitter)
        val out = ArrayList<Float>()
        var start = delay
        var index = 0
        while (start < until && (count == 0 || index < count) && index < 400) {
            out += start
            start += duration + pause
            index++
        }
        return out
    }

    fun loopPause(emitter: JsonObject): Float {
        val raw = emitter.get("loop_delay") ?: return 0f
        if (raw.isJsonPrimitive && raw.asJsonPrimitive.isNumber) return raw.asFloat.coerceAtLeast(0f)
        if (raw.isJsonArray && raw.asJsonArray.size() == 2) return raw.asJsonArray[0].asFloat.coerceAtLeast(0f)
        return 0f
    }
}

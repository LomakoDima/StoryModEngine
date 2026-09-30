package com.dimalab.storymodengine.client.editor.dock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonArray
import com.google.gson.JsonObject

enum class DockZone { CENTER, LEFT, RIGHT, TOP, BOTTOM }

private const val MIN_WEIGHT = 0.05f

sealed class DockNode {
    var parent: DockSplit? = null
}

class DockSplit(vertical: Boolean) : DockNode() {
    var vertical by mutableStateOf(vertical)
    val children = mutableStateListOf<DockNode>()
    val weights = mutableStateListOf<Float>()

    fun add(child: DockNode, index: Int = children.size, weight: Float = -1f) {
        val position = index.coerceIn(0, children.size)
        val share = if (weight > 0f) weight else 1f / (children.size + 1)
        val keep = (1f - share).coerceIn(0.05f, 1f)
        for (i in weights.indices) weights[i] = weights[i] * keep
        children.add(position, child)
        weights.add(position, share)
        child.parent = this
        normalize()
    }

    fun remove(child: DockNode) {
        val index = children.indexOfFirst { it === child }
        if (index < 0) return
        children.removeAt(index)
        weights.removeAt(index)
        child.parent = null
        normalize()
    }

    fun replace(child: DockNode, replacement: DockNode) {
        val index = children.indexOfFirst { it === child }
        if (index < 0) return
        children[index] = replacement
        replacement.parent = this
        child.parent = null
    }

    fun normalize() {
        while (weights.size < children.size) weights.add(1f / children.size.coerceAtLeast(1))
        while (weights.size > children.size) weights.removeAt(weights.size - 1)
        val total = weights.sum()
        if (total <= 0f) {
            for (i in weights.indices) weights[i] = 1f / weights.size
            return
        }
        for (i in weights.indices) weights[i] = (weights[i] / total).coerceAtLeast(MIN_WEIGHT)
        val corrected = weights.sum()
        for (i in weights.indices) weights[i] = weights[i] / corrected
    }
}

class DockGroup : DockNode() {
    var bounds: com.dimalab.storymodengine.client.ui.UiRect? = null
    val tabs = mutableStateListOf<String>()
    val pinned = mutableStateListOf<String>()
    var active by mutableStateOf<String?>(null)
    var collapsed by mutableStateOf(false)

    val isEmpty: Boolean get() = tabs.isEmpty()

    fun add(tabId: String, index: Int = tabs.size) {
        if (tabId in tabs) {
            active = tabId
            return
        }
        tabs.add(index.coerceIn(0, tabs.size), tabId)
        active = tabId
    }

    fun remove(tabId: String) {
        val index = tabs.indexOf(tabId)
        if (index < 0) return
        tabs.removeAt(index)
        pinned.remove(tabId)
        if (active == tabId) active = tabs.getOrNull(index) ?: tabs.getOrNull(index - 1)
    }
}

object DockTree {

    fun group(tabs: List<String>, active: String? = tabs.firstOrNull()): DockGroup {
        val node = DockGroup()
        node.tabs.addAll(tabs)
        node.active = active ?: tabs.firstOrNull()
        return node
    }

    fun split(vertical: Boolean, vararg children: Pair<DockNode, Float>): DockSplit {
        val node = DockSplit(vertical)
        for ((child, weight) in children) {
            node.children.add(child)
            node.weights.add(weight)
            child.parent = node
        }
        node.normalize()
        return node
    }

    fun groups(root: DockNode): List<DockGroup> {
        val out = ArrayList<DockGroup>()
        collect(root, out)
        return out
    }

    private fun collect(node: DockNode, out: MutableList<DockGroup>) {
        when (node) {
            is DockGroup -> out.add(node)
            is DockSplit -> for (child in node.children.toList()) collect(child, out)
        }
    }

    fun find(root: DockNode, tabId: String): DockGroup? = groups(root).firstOrNull { tabId in it.tabs }

    fun tabs(root: DockNode): List<String> = groups(root).flatMap { it.tabs }

    fun insert(target: DockGroup, zone: DockZone, tabId: String, root: DockNode): DockNode {
        if (zone == DockZone.CENTER) {
            target.add(tabId)
            return root
        }
        val fresh = group(listOf(tabId))
        val vertical = zone == DockZone.TOP || zone == DockZone.BOTTOM
        val before = zone == DockZone.LEFT || zone == DockZone.TOP
        val parent = target.parent
        if (parent != null && parent.vertical == vertical) {
            val index = parent.children.indexOfFirst { it === target }
            parent.add(fresh, if (before) index else index + 1)
            return root
        }
        val wrapper = DockSplit(vertical)
        if (parent == null) {
            wrapper.children.add(target)
            wrapper.weights.add(0.5f)
            target.parent = wrapper
            wrapper.add(fresh, if (before) 0 else 1, 0.35f)
            return wrapper
        }
        val index = parent.children.indexOfFirst { it === target }
        val weight = parent.weights.getOrElse(index) { 0.5f }
        parent.children[index] = wrapper
        wrapper.parent = parent
        parent.weights[index] = weight
        wrapper.children.add(target)
        wrapper.weights.add(0.5f)
        target.parent = wrapper
        wrapper.add(fresh, if (before) 0 else 1, 0.35f)
        return root
    }

    fun detach(group: DockGroup, root: DockNode): DockNode {
        if (!group.isEmpty) return root
        val parent = group.parent ?: return root
        parent.remove(group)
        return dissolve(parent, root)
    }

    private fun dissolve(split: DockSplit, root: DockNode): DockNode {
        if (split.children.size > 1) return root
        val only = split.children.firstOrNull()
        val parent = split.parent
        if (only == null) {
            if (parent == null) return group(emptyList())
            parent.remove(split)
            return dissolve(parent, root)
        }
        if (parent == null) {
            only.parent = null
            return only
        }
        parent.replace(split, only)
        return dissolve(parent, root)
    }

    fun prune(root: DockNode, known: (String) -> Boolean): DockNode {
        var current = root
        for (group in groups(current)) {
            for (tab in group.tabs.toList()) {
                if (!known(tab)) group.remove(tab)
            }
        }
        for (group in groups(current)) {
            if (group.isEmpty) current = detach(group, current)
        }
        return current
    }

    fun toJson(node: DockNode): JsonObject {
        val json = JsonObject()
        when (node) {
            is DockSplit -> {
                json.addProperty("type", "split")
                json.addProperty("vertical", node.vertical)
                val children = JsonArray()
                val weights = JsonArray()
                for (index in node.children.indices) {
                    children.add(toJson(node.children[index]))
                    weights.add(node.weights.getOrElse(index) { 0.5f })
                }
                json.add("children", children)
                json.add("weights", weights)
            }
            is DockGroup -> {
                json.addProperty("type", "group")
                val tabs = JsonArray()
                node.tabs.forEach { tabs.add(it) }
                json.add("tabs", tabs)
                val pinned = JsonArray()
                node.pinned.forEach { pinned.add(it) }
                json.add("pinned", pinned)
                node.active?.let { json.addProperty("active", it) }
                json.addProperty("collapsed", node.collapsed)
            }
        }
        return json
    }

    fun fromJson(json: JsonObject): DockNode {
        if (json.get("type")?.asString == "split") {
            val node = DockSplit(json.get("vertical")?.asBoolean ?: false)
            val children = json.getAsJsonArray("children") ?: JsonArray()
            val weights = json.getAsJsonArray("weights") ?: JsonArray()
            for (index in 0 until children.size()) {
                val child = fromJson(children.get(index).asJsonObject)
                node.children.add(child)
                node.weights.add(weights.get(index)?.asFloat ?: 0.5f)
                child.parent = node
            }
            node.normalize()
            return node
        }
        val node = DockGroup()
        json.getAsJsonArray("tabs")?.forEach { node.tabs.add(it.asString) }
        json.getAsJsonArray("pinned")?.forEach { node.pinned.add(it.asString) }
        node.active = json.get("active")?.asString ?: node.tabs.firstOrNull()
        node.collapsed = json.get("collapsed")?.asBoolean ?: false
        if (node.active !in node.tabs) node.active = node.tabs.firstOrNull()
        return node
    }

}

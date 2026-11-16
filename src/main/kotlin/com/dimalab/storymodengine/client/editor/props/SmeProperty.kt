package com.dimalab.storymodengine.client.editor.props

import androidx.compose.runtime.Composable
import kotlin.math.abs

enum class SmePropertyKind { TEXT, NUMBER, ANGLE, VECTOR3, BOOL, CHOICE, COLOR, MODEL, SOUND, PARTICLE, VFX, LABEL, ACTION, CUSTOM }

class SmeOption(val id: String, val label: String)

class SmeAxis(val label: String, val color: Int, val enabled: Boolean = true)

class SmeProperty(
    val id: String,
    val label: String,
    val category: String,
    val kind: SmePropertyKind,
    val tooltip: String? = null,
    val readOnly: Boolean = false,
    val advanced: Boolean = false,
    val options: List<SmeOption> = emptyList(),
    val axes: List<SmeAxis> = emptyList(),
    val step: Double = 0.1,
    val decimals: Int = 2,
    val min: Double? = null,
    val max: Double? = null,
    val uniformLock: Boolean = false,
    val placeholder: String = "",
    val get: () -> Any? = { null },
    val set: ((Any?) -> Unit)? = null,
    val default: (() -> Any?)? = null,
    val action: (() -> Unit)? = null,
    val custom: (@Composable () -> Unit)? = null,
    val badge: String? = null,
) {
    val editable: Boolean get() = set != null && !readOnly

    fun defaultValue(): Any? = default?.invoke()

    fun isDefault(): Boolean {
        val expected = default?.invoke() ?: return true
        return same(get(), expected)
    }

    fun reset() {
        val expected = default?.invoke() ?: return
        set?.invoke(expected)
    }

    companion object {
        val AXIS_X = 0xFFE06C6C.toInt()
        val AXIS_Y = 0xFF7FC97F.toInt()
        val AXIS_Z = 0xFF6C9CE0.toInt()

        fun xyz(enabledX: Boolean = true, enabledY: Boolean = true, enabledZ: Boolean = true): List<SmeAxis> = listOf(
            SmeAxis("X", AXIS_X, enabledX),
            SmeAxis("Y", AXIS_Y, enabledY),
            SmeAxis("Z", AXIS_Z, enabledZ),
        )

        fun same(a: Any?, b: Any?): Boolean = when {
            a is Double && b is Double -> abs(a - b) < 1e-4
            a is DoubleArray && b is DoubleArray ->
                a.size == b.size && a.indices.all { abs(a[it] - b[it]) < 1e-4 }
            else -> a == b
        }
    }
}

fun interface SmePropertySource {
    fun properties(targets: List<Any>): List<SmeProperty>
}

object SmeProperties {

    private val sources = ArrayList<SmePropertySource>()

    fun register(source: SmePropertySource) {
        sources += source
    }

    fun of(targets: List<Any>): List<SmeProperty> {
        if (targets.isEmpty()) return emptyList()
        val out = ArrayList<SmeProperty>()
        for (source in sources) out.addAll(source.properties(targets))
        return out
    }

    fun categories(properties: List<SmeProperty>): List<String> =
        properties.map { it.category }.distinct()
}

class SmeMultiValue(val shared: Any?, val mixed: Boolean)

fun mergedValue(properties: List<SmeProperty>): SmeMultiValue {
    if (properties.isEmpty()) return SmeMultiValue(null, false)
    val first = properties.first().get()
    for (index in 1 until properties.size) {
        if (!SmeProperty.same(first, properties[index].get())) return SmeMultiValue(first, true)
    }
    return SmeMultiValue(first, false)
}

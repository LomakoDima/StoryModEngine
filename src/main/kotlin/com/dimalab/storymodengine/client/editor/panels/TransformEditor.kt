package com.dimalab.storymodengine.client.editor.panels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextFilter
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.focused
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.height
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.entity.custom.ModelEntity
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.phys.Vec3
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private data class TransformValues(
    val position: Vec3,
    val rotation: Vector3f,
    val scale: Vector3f?,
    val yaw: Float,
    val prop: Boolean,
    val actorKind: com.dimalab.storymodengine.common.actor.ActorKind? = null,
)

private fun readTransform(entity: Entity): TransformValues {
    if (entity is ModelEntity) {
        val euler = entity.modelRotation().getEulerAnglesYXZ(Vector3f())
        val degrees = Vector3f(
            Math.toDegrees(euler.x.toDouble()).toFloat(),
            Math.toDegrees(euler.y.toDouble()).toFloat(),
            Math.toDegrees(euler.z.toDouble()).toFloat(),
        )
        return TransformValues(entity.position(), degrees, Vector3f(entity.modelScale()), entity.yRot, true)
    }
    return TransformValues(entity.position(), Vector3f(entity.xRot, entity.yRot, 0f), null, entity.yRot, false,
        (entity as? com.dimalab.storymodengine.common.actor.SmeActorEntity)?.kind())
}

private fun approx(a: Double, b: Double, epsilon: Double) = abs(a - b) < epsilon

private fun sameTransform(a: TransformValues?, b: TransformValues): Boolean {
    if (a == null) return false
    val positionOk = approx(a.position.x, b.position.x, 1e-3) && approx(a.position.y, b.position.y, 1e-3) && approx(a.position.z, b.position.z, 1e-3)
    val rotationOk = approx(a.rotation.x.toDouble(), b.rotation.x.toDouble(), 0.05) &&
        approx(a.rotation.y.toDouble(), b.rotation.y.toDouble(), 0.05) &&
        approx(a.rotation.z.toDouble(), b.rotation.z.toDouble(), 0.05)
    val scaleOk = (a.scale == null && b.scale == null) || (a.scale != null && b.scale != null &&
        approx(a.scale.x.toDouble(), b.scale.x.toDouble(), 1e-3) &&
        approx(a.scale.y.toDouble(), b.scale.y.toDouble(), 1e-3) &&
        approx(a.scale.z.toDouble(), b.scale.z.toDouble(), 1e-3))
    return positionOk && rotationOk && scaleOk && a.prop == b.prop
}

@Composable
fun TransformEditor(entityId: Int) {
    val colors = LocalUiTheme.current.colors
    var values by remember(entityId) { mutableStateOf<TransformValues?>(null) }

    LaunchedEffect(entityId) {
        while (isActive) {
            withFrameNanos { }
            val entity = Minecraft.getInstance().level?.getEntity(entityId) ?: continue
            val next = readTransform(entity)
            if (!sameTransform(values, next)) values = next
        }
    }

    val current = values ?: return
    val editable = EditorWorldOps.canEdit()

    fun entity(): Entity? = Minecraft.getInstance().level?.getEntity(entityId)

    fun commit(position: Vec3 = current.position, rotation: Vector3f = current.rotation, scale: Vector3f? = current.scale) {
        val target = entity() ?: return
        if (target is ModelEntity) {
            val quaternion = Quaternionf().rotationYXZ(
                Math.toRadians(rotation.y.toDouble()).toFloat(),
                Math.toRadians(rotation.x.toDouble()).toFloat(),
                Math.toRadians(rotation.z.toDouble()).toFloat(),
            )
            val clamped = Vector3f(scale ?: Vector3f(1f)).let {
                Vector3f(
                    it.x.coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE),
                    it.y.coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE),
                    it.z.coerceIn(ModelEntity.MIN_SCALE, ModelEntity.MAX_SCALE),
                )
            }
            EditorWorldOps.setPropTransform(target, position, quaternion, clamped)
        } else {
            if (target is com.dimalab.storymodengine.common.actor.SmeActorEntity) {
                EditorWorldOps.setActorTransform(target, position, rotation.y, rotation.x)
            } else {
                EditorWorldOps.moveEntity(target, position, rotation.y)
            }
        }
    }

    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(0f, 4f, 0f, 0f)) {
        Text("Трансформация", modifier = Modifier.fontStyle(bold = true).textWrap(false))
        VectorRow("Позиция", listOf(current.position.x, current.position.y, current.position.z), 0.1, 2, editable) { axis, value ->
            val p = current.position
            commit(position = when (axis) {
                0 -> Vec3(value, p.y, p.z)
                1 -> Vec3(p.x, value, p.z)
                else -> Vec3(p.x, p.y, value)
            })
        }
        if (current.prop) {
            VectorRow("Поворот", listOf(current.rotation.x.toDouble(), current.rotation.y.toDouble(), current.rotation.z.toDouble()), 1.0, 1, editable) { axis, value ->
                val r = Vector3f(current.rotation)
                when (axis) {
                    0 -> r.x = value.toFloat()
                    1 -> r.y = value.toFloat()
                    else -> r.z = value.toFloat()
                }
                commit(rotation = r)
            }
            val scale = current.scale ?: Vector3f(1f)
            VectorRow("Масштаб", listOf(scale.x.toDouble(), scale.y.toDouble(), scale.z.toDouble()), 0.01, 2, editable) { axis, value ->
                val s = Vector3f(scale)
                when (axis) {
                    0 -> s.x = value.toFloat()
                    1 -> s.y = value.toFloat()
                    else -> s.z = value.toFloat()
                }
                commit(scale = s)
            }
        } else {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Text("Поворот", modifier = Modifier.width(UiLength.Px(LABEL_WIDTH)).fontSize(8f).textWrap(false).foreground(colors.textMuted))
                if (current.actorKind == com.dimalab.storymodengine.common.actor.ActorKind.CAMERA) {
                    AxisField("X", 0xFFE5534B.toInt(), current.rotation.x.toDouble(), 1.0, 1, editable, Modifier.grow(1f)) { value ->
                        commit(rotation = Vector3f(value.toFloat().coerceIn(-90f, 90f), current.rotation.y, 0f))
                    }
                }
                AxisField("Y", 0xFF6BD68A.toInt(), current.yaw.toDouble(), 1.0, 1, editable, Modifier.grow(1f)) { value ->
                    commit(rotation = Vector3f(current.rotation.x, value.toFloat(), 0f))
                }
            }
        }
        if (!editable) {
            Text("Нужны права оператора для изменений", modifier = Modifier.fontSize(7f).foreground(colors.danger))
        }
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            Button("Фокус (F)", { entity()?.let { EditorCamera.focus(it) } }, variant = UiButtonVariant.GHOST)
            if (current.prop || current.actorKind != null) {
                Button("Дубль", { EditorWorldOps.duplicate(entity()) }, enabled = editable, variant = UiButtonVariant.GHOST)
            }
            val target = entity()
            if (target != null && target !is Player) {
                Button("Удалить", { EditorWorldOps.delete(entity()) }, enabled = editable, variant = UiButtonVariant.DANGER)
            }
        }
    }
}

@Composable
private fun VectorRow(label: String, values: List<Double>, step: Double, decimals: Int, enabled: Boolean, onChange: (Int, Double) -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(label, modifier = Modifier.width(UiLength.Px(LABEL_WIDTH)).fontSize(8f).textWrap(false).foreground(colors.textMuted))
        AXES.forEachIndexed { axis, (name, color) ->
            AxisField(name, color, values[axis], step, decimals, enabled, Modifier.grow(1f)) { onChange(axis, it) }
        }
    }
}

private val AXES = listOf("X" to 0xFFE5534B.toInt(), "Y" to 0xFF6BD68A.toInt(), "Z" to 0xFF5B9BF0.toInt())

private fun format(value: Double, decimals: Int): String {
    val factor = Math.pow(10.0, decimals.toDouble())
    val rounded = round(value * factor) / factor
    return String.format(Locale.ROOT, "%.${decimals}f", rounded).trimEnd('0').trimEnd('.').ifEmpty { "0" }.let { if (it == "-0") "0" else it }
}

@Composable
private fun AxisField(
    name: String,
    color: Int,
    value: Double,
    step: Double,
    decimals: Int,
    enabled: Boolean,
    modifier: Modifier,
    onChange: (Double) -> Unit,
) {
    val colors = LocalUiTheme.current.colors
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    var dragStartValue by remember { mutableStateOf(0.0) }
    var dragStartX by remember { mutableStateOf(0f) }

    fun commitBuffer() {
        buffer.replace(',', '.').toDoubleOrNull()?.let { if (it.isFinite()) onChange(it) }
    }

    Row(
        modifier = Modifier
            .height(UiLength.Px(FIELD_HEIGHT))
            .gap(0f)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .borderRadius(3f)
            .background(if (editing) colors.surface else withAlpha(0xFF000000.toInt(), 0x50))
            .border(1f, if (editing) colors.accent else withAlpha(colors.border, 0x90), 3f)
            .hovered { border(1f, if (editing) colors.accent else colors.borderHover, 3f) }
            .then(modifier),
    ) {
        Box(
            modifier = Modifier
                .size(UiLength.Px(AXIS_WIDTH), UiLength.Percent(100f))
                .cursor(if (enabled) UiCursorShape.GRAB else UiCursorShape.DEFAULT)
                .hovered { background(withAlpha(color, 0x40)) }
                .onPress { event ->
                    dragStartValue = value
                    dragStartX = event.x
                }
                .onDrag { event ->
                    if (enabled) {
                        val delta = ((event.x - dragStartX) / 2f).toDouble() * step
                        onChange(dragStartValue + delta)
                    }
                },
        ) {
            Text(name, modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).fontSize(8f).fontStyle(bold = true).textWrap(false).foreground(color))
        }
        Box(modifier = Modifier.size(UiLength.Px(1f), UiLength.Px(FIELD_HEIGHT - 6f)).background(withAlpha(colors.border, 0xC0)))
        TextField(
            value = if (editing) buffer else format(value, decimals),
            onValueChange = { buffer = it },
            enabled = enabled,
            filter = UiTextFilter.DECIMAL,
            onSubmit = { commitBuffer() },
            onFocusChange = { focused ->
                if (focused) {
                    buffer = format(value, decimals)
                } else if (editing) {
                    commitBuffer()
                }
                editing = focused
            },
            modifier = Modifier
                .size(UiLength.Auto, UiLength.Fit)
                .grow(1f)
                .padding(3f, 2f)
                .fontSize(8f)
                .background(0)
                .border(0f, 0, 0f)
                .hovered { border(0f, 0, 0f) }
                .focused { border(0f, 0, 0f) },
        )
    }
}

private const val LABEL_WIDTH = 40f
private const val AXIS_WIDTH = 11f
private const val FIELD_HEIGHT = 15f

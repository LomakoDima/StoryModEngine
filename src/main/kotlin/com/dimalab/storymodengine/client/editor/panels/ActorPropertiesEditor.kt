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
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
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
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.actor.ActorProp
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraft.core.particles.SimpleParticleType
import net.minecraft.nbt.CompoundTag
import net.minecraftforge.registries.ForgeRegistries
import java.util.Locale

private val CHOICE_TITLES = mapOf("loop" to "Цикл", "interval" to "С интервалом", "box" to "Коробка", "sphere" to "Сфера")

private val SOUND_IDS: List<String> by lazy { ForgeRegistries.SOUND_EVENTS.keys.map { it.toString() }.sorted() }
private val PARTICLE_IDS: List<String> by lazy {
    ForgeRegistries.PARTICLE_TYPES.entries.filter { it.value is SimpleParticleType }.map { it.key.location().toString() }.sorted()
}

private data class ActorSnapshot(val kind: ActorKind, val name: String, val props: CompoundTag)

@Composable
fun ActorPropertiesEditor(entityId: Int) {
    val colors = LocalUiTheme.current.colors
    var snapshot by remember(entityId) { mutableStateOf<ActorSnapshot?>(null) }

    LaunchedEffect(entityId) {
        while (isActive) {
            withFrameNanos { }
            val actor = Minecraft.getInstance().level?.getEntity(entityId) as? SmeActorEntity ?: continue
            val next = ActorSnapshot(actor.kind(), actor.actorName(), actor.props())
            if (next != snapshot) snapshot = next
        }
    }

    val current = snapshot ?: return
    val editable = EditorWorldOps.canEdit()

    fun actor(): SmeActorEntity? = Minecraft.getInstance().level?.getEntity(entityId) as? SmeActorEntity

    fun commit(key: String, write: CompoundTag.() -> Unit) {
        val target = actor() ?: return
        val props = target.props()
        props.write()
        EditorWorldOps.setActorProps(target, props)
    }

    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(0f, 6f, 0f, 0f)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Icon(current.kind.icon(), 11f, current.kind.color())
            Text("Актёр · ${current.kind.title()}", modifier = Modifier.fontStyle(bold = true).textWrap(false))
        }
        PropertyRow("Имя") {
            CommitTextField(current.name, editable) { value -> actor()?.let { EditorWorldOps.rename(it, value) } }
        }
        val sphere = current.props.getString("shape") == "sphere"
        for (prop in current.kind.props()) {
            if (current.kind.hasShape() && ((sphere && prop.key().startsWith("size")) || (!sphere && prop.key() == "radius"))) continue
            PropEditor(prop, current.props, editable) { write -> commit(prop.key(), write) }
        }
        ActorHint(current)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f)) {
            if (current.kind.isNamedPoint()) {
                Button("Копировать имя", { Minecraft.getInstance().keyboardHandler.clipboard = current.name }, variant = UiButtonVariant.GHOST)
            }
            if (current.kind == ActorKind.CAMERA) {
                Button("Смотреть", {
                    actor()?.let { EditorCamera.lookFrom(it.position().add(0.0, 0.25, 0.0), it.yRot, it.xRot) }
                }, variant = UiButtonVariant.GHOST)
            }
        }
    }
}

@Composable
private fun ActorHint(current: ActorSnapshot) {
    val colors = LocalUiTheme.current.colors
    val hint = when (current.kind) {
        ActorKind.ZONE -> "В .sme: trigger \"id\" { when player enters \"${current.name}\" … }"
        ActorKind.TRIGGER -> "Действие — строки .sme, например: dialogue guard_intro, play_sound \"minecraft:block.bell.use\""
        ActorKind.WAYPOINT -> "В .sme: npc_move_to_waypoint \"npc\" \"${current.name}\" или teleport_to_waypoint \"${current.name}\""
        ActorKind.CAMERA -> "В .sme: camera_view \"${current.name}\" 3"
        ActorKind.LIGHT -> "Ставит невидимый блок света в точке актёра"
        ActorKind.SOUND -> "Слышно в пределах дальности, «Цикл» — непрерывно"
        ActorKind.PARTICLE -> "Частицы видны игрокам в пределах дальности"
    }
    Text(hint, modifier = Modifier.width(UiLength.Percent(100f)).fontSize(7f).foreground(colors.textMuted))
}

@Composable
private fun PropertyRow(label: String, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(label, modifier = Modifier.width(UiLength.Px(58f)).fontSize(8f).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        Box(modifier = Modifier.grow(1f).width(UiLength.Auto)) {
            content()
        }
    }
}

@Composable
private fun PropEditor(prop: ActorProp, props: CompoundTag, enabled: Boolean, commit: (CompoundTag.() -> Unit) -> Unit) {
    val key = prop.key()
    when (prop.type()) {
        ActorProp.Type.INT -> PropertyRow(prop.label()) {
            NumberInput(props.getInt(key).toDouble(), 0, enabled) { value ->
                commit { putInt(key, value.toInt().coerceIn(prop.min().toInt(), prop.max().toInt())) }
            }
        }
        ActorProp.Type.FLOAT -> PropertyRow(prop.label()) {
            NumberInput(props.getDouble(key), 2, enabled) { value -> commit { putDouble(key, value.coerceIn(prop.min(), prop.max())) } }
        }
        ActorProp.Type.BOOL -> Checkbox(props.getBoolean(key), { value -> if (enabled) commit { putBoolean(key, value) } }, label = prop.label(), enabled = enabled)
        ActorProp.Type.CHOICE -> PropertyRow(prop.label()) {
            Dropdown(
                options = prop.choices(),
                selected = props.getString(key),
                onSelect = { value -> commit { putString(key, value) } },
                label = { CHOICE_TITLES[it] ?: it },
                enabled = enabled,
                modifier = Modifier.width(UiLength.Percent(100f)),
            )
        }
        ActorProp.Type.STRING -> PropertyRow(prop.label()) {
            CommitTextField(props.getString(key), enabled) { value -> commit { putString(key, value) } }
        }
        ActorProp.Type.TEXT -> Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
            val colors = LocalUiTheme.current.colors
            Text(prop.label(), modifier = Modifier.fontSize(8f).foreground(colors.textMuted))
            ScriptField(props.getString(key), enabled) { value -> commit { putString(key, value) } }
        }
        ActorProp.Type.SOUND -> PropertyRow(prop.label()) {
            RegistryPicker(props.getString(key), SOUND_IDS, enabled) { value -> commit { putString(key, value) } }
        }
        ActorProp.Type.PARTICLE -> PropertyRow(prop.label()) {
            RegistryPicker(props.getString(key), PARTICLE_IDS, enabled) { value -> commit { putString(key, value) } }
        }
    }
}

private fun formatNumber(value: Double, decimals: Int): String =
    if (decimals == 0) value.toLong().toString()
    else String.format(Locale.ROOT, "%.${decimals}f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }

@Composable
private fun NumberInput(value: Double, decimals: Int, enabled: Boolean, onCommit: (Double) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    fun commit() {
        buffer.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let(onCommit)
    }
    TextField(
        value = if (editing) buffer else formatNumber(value, decimals),
        onValueChange = { buffer = it },
        enabled = enabled,
        filter = if (decimals == 0) UiTextFilter.INTEGER else UiTextFilter.DECIMAL,
        onSubmit = { commit() },
        onFocusChange = { focused ->
            if (focused) buffer = formatNumber(value, decimals) else if (editing) commit()
            editing = focused
        },
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

@Composable
private fun CommitTextField(value: String, enabled: Boolean, onCommit: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    fun commit() {
        if (buffer != value) onCommit(buffer)
    }
    TextField(
        value = if (editing) buffer else value,
        onValueChange = { buffer = it },
        enabled = enabled,
        onSubmit = { commit() },
        onFocusChange = { focused ->
            if (focused) buffer = value else if (editing) commit()
            editing = focused
        },
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

@Composable
private fun ScriptField(value: String, enabled: Boolean, onCommit: (String) -> Unit) {
    var buffer by remember(value) { mutableStateOf(value) }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        TextField(
            value = buffer,
            onValueChange = { buffer = it },
            enabled = enabled,
            singleLine = false,
            maxLines = 6,
            placeholder = "dialogue guard_intro",
            modifier = Modifier.width(UiLength.Percent(100f)).fontFamily("minecraft:default"),
        )
        if (buffer != value) {
            Row(modifier = Modifier.gap(3f)) {
                Button("Применить", { onCommit(buffer) }, enabled = enabled, variant = UiButtonVariant.PRIMARY)
                Button("Отмена", { buffer = value }, variant = UiButtonVariant.GHOST)
            }
        }
    }
}

@Composable
private fun RegistryPicker(value: String, options: List<String>, enabled: Boolean, onCommit: (String) -> Unit) {
    val colors = LocalUiTheme.current.colors
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    val query = buffer.trim().lowercase(Locale.ROOT)
    val suggestions = if (editing) options.asSequence().filter { query.isEmpty() || it.contains(query) }.take(8).toList() else emptyList()
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(1f)) {
        TextField(
            value = if (editing) buffer else value,
            onValueChange = { buffer = it },
            enabled = enabled,
            onSubmit = {
                val chosen = options.firstOrNull { it == buffer.trim() } ?: suggestions.firstOrNull()
                if (chosen != null) onCommit(chosen)
            },
            onFocusChange = { focused ->
                if (focused) buffer = value
                editing = focused
            },
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
        for (suggestion in suggestions) {
            Box(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(3f, 1f)
                    .borderRadius(2f)
                    .background(withAlpha(0xFF000000.toInt(), 0x40))
                    .cursor(UiCursorShape.POINTER)
                    .hovered { background(colors.surfaceHover) }
                    .onPress { onCommit(suggestion) },
            ) {
                Text(suggestion, modifier = Modifier.fontSize(7f).textOverflow(UiTextOverflow.ELLIPSIS))
            }
        }
    }
}

package com.dimalab.storymodengine.client.editor.world

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.CollapsibleSection
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dialog
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Slider
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.Tooltip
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
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.world.WorldSettingsApplyPacket
import kotlinx.coroutines.isActive
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.language.I18n
import net.minecraft.nbt.CompoundTag
import java.util.Locale

private object WorldPanelState {
    val expanded = mutableStateMapOf(
        "time" to true, "weather" to true, "world" to true, "spawn" to false, "border" to false,
        "rules" to false, "presets" to false, "info" to false,
    )
    var ruleQuery by mutableStateOf("")
}

private val TIME_PRESETS = listOf("Рассвет" to 23000L, "Утро" to 1000L, "Полдень" to 6000L, "Закат" to 12000L, "Ночь" to 14000L, "Полночь" to 18000L)
private val SPEED_PRESETS = listOf(0.5, 1.0, 2.0, 5.0, 10.0)
private val WEATHERS = listOf("clear", "rain", "thunder")
private val WEATHER_TITLES = listOf("Ясно", "Дождь", "Гроза")
private val DIFFICULTIES = listOf("peaceful", "easy", "normal", "hard")
private val DIFFICULTY_TITLES = listOf("Мирный", "Лёгкий", "Норм.", "Сложный")
private val GAME_MODES = listOf("survival", "creative", "adventure", "spectator")
private val GAME_MODE_TITLES = mapOf("survival" to "Выживание", "creative" to "Творческий", "adventure" to "Приключение", "spectator" to "Наблюдатель")

private fun clock(dayTime: Long): String {
    val t = ((dayTime % 24000L) + 24000L + 6000L) % 24000L
    return String.format(Locale.ROOT, "%02d:%02d", t / 1000L, (t % 1000L) * 60L / 1000L)
}

private fun tag(block: CompoundTag.() -> Unit): CompoundTag = CompoundTag().apply(block)

private fun formatNumber(value: Double, decimals: Int): String =
    if (decimals == 0) value.toLong().toString()
    else String.format(Locale.ROOT, "%.${decimals}f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }

private fun ruleTitle(key: String): String {
    val id = "gamerule.$key"
    return if (I18n.exists(id)) I18n.get(id) else key
}

@Composable
fun WorldSettingsPanel() {
    val colors = LocalUiTheme.current.colors
    LaunchedEffect(Unit) {
        WorldSettingsClient.request(true)
        while (isActive) {
            withFrameNanos { }
            WorldSettingsClient.request()
        }
    }
    val snapshot = WorldSettingsClient.state
    val editable = EditorWorldOps.canEdit()
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).padding(4f).gap(4f).scrollable()) {
        if (snapshot == null) {
            Text(if (editable) "Загрузка настроек мира…" else "Нужны права оператора (уровень 2)", modifier = Modifier.padding(4f, 10f).foreground(colors.textMuted))
            return@Column
        }
        if (!editable) {
            Text("Только просмотр: нужны права оператора", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.danger))
        }
        Header(snapshot)
        Section("time", "Время") { TimeSection(snapshot, editable) }
        Section("weather", "Погода") { WeatherSection(snapshot, editable) }
        Section("world", "Мир и режим") { WorldSection(snapshot, editable) }
        Section("spawn", "Точка спавна") { SpawnSection(snapshot, editable) }
        Section("border", "Граница мира") { BorderSection(snapshot, editable) }
        Section("rules", "Правила игры") { RulesSection(snapshot, editable) }
        Section("presets", "Пресеты") { PresetsSection(snapshot, editable) }
        Section("info", "Инфо и уборка") { InfoSection(snapshot, editable) }
    }
}

@Composable
private fun Header(snapshot: CompoundTag) {
    val colors = LocalUiTheme.current.colors
    val info = snapshot.getCompound("info")
    val recent = System.currentTimeMillis() - WorldSettingsClient.messageAt < 4000L
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Icon("settings", 11f, colors.accent)
        Column(modifier = Modifier.grow(1f).gap(1f)) {
            Text(info.getString("level"), modifier = Modifier.fontStyle(bold = true).textOverflow(UiTextOverflow.ELLIPSIS))
            Text(
                "День ${snapshot.getLong("day")} · ${clock(snapshot.getLong("time"))} · ${info.getString("dimension")}",
                modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted).textOverflow(UiTextOverflow.ELLIPSIS),
            )
        }
        IconButton("refresh", "Обновить") { WorldSettingsClient.request(true) }
    }
    if (recent && WorldSettingsClient.message.isNotEmpty()) {
        Text(WorldSettingsClient.message, modifier = Modifier.width(UiLength.Percent(100f)).padding(3f, 2f).borderRadius(3f)
            .background(withAlpha(colors.accent, 0x30)).textStyle(UiTextRole.CAPTION))
    }
}

@Composable
private fun Section(id: String, title: String, content: @Composable () -> Unit) {
    val expanded = WorldPanelState.expanded[id] ?: false
    CollapsibleSection(title, expanded, { WorldPanelState.expanded[id] = !expanded }, modifier = Modifier.width(UiLength.Percent(100f))) {
        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).padding(2f, 3f)) {
            content()
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(label, modifier = Modifier.width(UiLength.Px(62f)).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(colors.textMuted))
        Box(modifier = Modifier.grow(1f).width(UiLength.Auto)) {
            content()
        }
    }
}

@Composable
private fun IconButton(icon: String, hint: String, onClick: () -> Unit) {
    val colors = LocalUiTheme.current.colors
    Tooltip(hint) {
        Box(
            modifier = Modifier.padding(3f).borderRadius(3f).cursor(UiCursorShape.POINTER)
                .hovered { background(colors.surfaceHover) }.onClick { onClick() },
        ) {
            Icon(icon, 9f, colors.textMuted)
        }
    }
}

@Composable
private fun ChipRow(items: List<String>, enabled: Boolean, onPick: (Int) -> Unit) {
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        items.forEachIndexed { index, title ->
            Button(title, { onPick(index) }, enabled = enabled, variant = UiButtonVariant.GHOST)
        }
    }
}

@Composable
private fun CommitNumber(value: Double, decimals: Int, enabled: Boolean, onCommit: (Double) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var buffer by remember { mutableStateOf("") }
    var dragged by remember { mutableStateOf<Double?>(null) }
    fun commit() {
        buffer.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let(onCommit)
    }
    TextField(
        value = if (editing) buffer else formatNumber(dragged ?: value, decimals),
        onValueChange = { buffer = it },
        enabled = enabled,
        filter = if (decimals == 0) UiTextFilter.INTEGER else UiTextFilter.DECIMAL,
        onSubmit = { commit() },
        onFocusChange = { focused ->
            if (focused) buffer = formatNumber(value, decimals) else if (editing) commit()
            editing = focused
        },
        scrub = com.dimalab.storymodengine.client.ui.UiScrub(
            value = { value },
            perPixel = com.dimalab.storymodengine.client.ui.UiScrub.perPixelFor(decimals, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY),
            decimals = decimals,
            onScrub = { dragged = it },
            onScrubEnd = { next ->
                dragged = null
                if (next != value) onCommit(next)
            },
        ),
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
}

@Composable
private fun RuleToggle(snapshot: CompoundTag, key: String, label: String, enabled: Boolean) {
    val value = WorldSettingsClient.rule(snapshot, key) ?: return
    val on = value == "true"
    Checkbox(on, { checked ->
        WorldSettingsClient.changeRule("$label: ${if (checked) "вкл" else "выкл"}", key, value, checked.toString())
    }, label = label, enabled = enabled)
}

@Composable
private fun TimeSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val time = snapshot.getLong("time")
    val dayBase = Math.floorDiv(time, 24000L) * 24000L
    var dragStart by remember { mutableStateOf<Long?>(null) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = dragValue ?: (Math.floorMod(time, 24000L)).toFloat()
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Text(clock(shown.toLong()), modifier = Modifier.textStyle(UiTextRole.TITLE).fontStyle(bold = true))
        Text("тик ${shown.toLong()}", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
    Slider(
        value = shown, min = 0f, max = 23999f, step = 50f, enabled = editable,
        onValueChange = { v ->
            if (dragStart == null) dragStart = time
            dragValue = v
            WorldSettingsClient.live(tag { putLong("time", dayBase + v.toLong()) })
        },
        onValueCommit = { v ->
            val before = dragStart ?: time
            WorldSettingsClient.change("Время: ${clock(v.toLong())}", "time", tag { putLong("time", before) }, tag { putLong("time", dayBase + v.toLong()) })
            dragStart = null
            dragValue = null
        },
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
    ChipRow(TIME_PRESETS.map { it.first }, editable) { index ->
        val (title, value) = TIME_PRESETS[index]
        WorldSettingsClient.change("Время: $title", null, tag { putLong("time", time) }, tag { putLong("time", dayBase + value) })
    }
    RuleToggle(snapshot, "doDaylightCycle", "Смена дня и ночи", editable)
    val speed = snapshot.getDouble("timeSpeed")
    var speedDrag by remember { mutableStateOf<Float?>(null) }
    var speedStart by remember { mutableStateOf<Double?>(null) }
    Field("Скорость") {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Slider(
                value = speedDrag ?: speed.toFloat(), min = 0f, max = 20f, step = 0.1f, enabled = editable,
                onValueChange = { v ->
                    if (speedStart == null) speedStart = speed
                    speedDrag = v
                    WorldSettingsClient.live(tag { putDouble("timeSpeed", v.toDouble()) })
                },
                onValueCommit = { v ->
                    WorldSettingsClient.change(String.format(Locale.ROOT, "Скорость времени ×%.1f", v), "timeSpeed",
                        tag { putDouble("timeSpeed", speedStart ?: speed) }, tag { putDouble("timeSpeed", v.toDouble()) })
                    speedStart = null
                    speedDrag = null
                },
                modifier = Modifier.grow(1f),
            )
            Text(String.format(Locale.ROOT, "×%.1f", (speedDrag ?: speed.toFloat())), modifier = Modifier.width(UiLength.Px(30f)).textWrap(false))
        }
    }
    ChipRow(SPEED_PRESETS.map { "×" + formatNumber(it, 1) }, editable) { index ->
        val value = SPEED_PRESETS[index]
        WorldSettingsClient.change("Скорость времени ×${formatNumber(value, 1)}", null, tag { putDouble("timeSpeed", speed) }, tag { putDouble("timeSpeed", value) })
    }
    if (WorldSettingsClient.rule(snapshot, "doDaylightCycle") == "false") {
        Text("Цикл остановлен — скорость не действует", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    }
}

@Composable
private fun WeatherSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val weather = snapshot.getString("weather")
    val remaining = snapshot.getInt("weatherTime")
    var minutes by remember { mutableStateOf(0.0) }
    SegmentedControl(WEATHER_TITLES, WEATHERS.indexOf(weather), { index ->
        if (!editable) return@SegmentedControl
        val ticks = (minutes * 1200.0).toInt()
        WorldSettingsClient.change("Погода: ${WEATHER_TITLES[index]}", null,
            tag { putString("weather", weather); putInt("weatherTime", remaining) },
            tag { putString("weather", WEATHERS[index]); putInt("weatherTime", ticks) })
    }, segmentWidth = 50f)
    Field("Длит., мин") {
        CommitNumber(minutes, 1, editable) { minutes = it.coerceIn(0.0, 800.0) }
    }
    Text(
        (if (minutes <= 0.0) "0 — случайная длительность · " else "") + "осталось ~${remaining / 1200} мин",
        modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted),
    )
    RuleToggle(snapshot, "doWeatherCycle", "Смена погоды", editable)
    Text("Ветер VFX", modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
    val windAngle = snapshot.getFloat("windAngle").toDouble()
    val windStrength = snapshot.getFloat("windStrength").toDouble()
    val windGust = snapshot.getFloat("windGust").toDouble()
    Field("Направл., °") {
        CommitNumber(windAngle, 0, editable) { value ->
            WorldSettingsClient.change("Направление ветра", null,
                tag { putFloat("windAngle", windAngle.toFloat()) }, tag { putFloat("windAngle", value.toFloat()) })
        }
    }
    Field("Сила") {
        CommitNumber(windStrength, 2, editable) { value ->
            WorldSettingsClient.change("Сила ветра", null,
                tag { putFloat("windStrength", windStrength.toFloat()) }, tag { putFloat("windStrength", value.coerceIn(0.0, 30.0).toFloat()) })
        }
    }
    Field("Порывы") {
        CommitNumber(windGust, 2, editable) { value ->
            WorldSettingsClient.change("Порывы ветра", null,
                tag { putFloat("windGust", windGust.toFloat()) }, tag { putFloat("windGust", value.coerceIn(0.0, 1.0).toFloat()) })
        }
    }
    Text("Действует на эффекты с модулем world_wind", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
}

@Composable
private fun WorldSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val difficulty = snapshot.getString("difficulty")
    val locked = snapshot.getBoolean("difficultyLocked")
    val hardcore = snapshot.getBoolean("hardcore")
    Text("Сложность", modifier = Modifier.textStyle(UiTextRole.BODY).foreground(colors.textMuted))
    SegmentedControl(DIFFICULTY_TITLES, DIFFICULTIES.indexOf(difficulty), { index ->
        if (!editable || hardcore) return@SegmentedControl
        WorldSettingsClient.change("Сложность: ${DIFFICULTY_TITLES[index]}", null,
            tag { putString("difficulty", difficulty) }, tag { putString("difficulty", DIFFICULTIES[index]) })
    }, segmentWidth = 44f)
    if (hardcore) Text("Хардкор: сложность зафиксирована", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.danger))
    Checkbox(locked, { value ->
        WorldSettingsClient.change(if (value) "Сложность заблокирована" else "Сложность разблокирована", null,
            tag { putBoolean("difficultyLocked", locked) }, tag { putBoolean("difficultyLocked", value) })
    }, label = "Заблокировать сложность", enabled = editable && !hardcore)
    val defaultMode = snapshot.getString("defaultGameMode")
    Field("По умолч.") {
        Dropdown(GAME_MODES, defaultMode, { mode ->
            WorldSettingsClient.change("Режим по умолчанию: ${GAME_MODE_TITLES[mode]}", null,
                tag { putString("defaultGameMode", defaultMode) }, tag { putString("defaultGameMode", mode) })
        }, label = { GAME_MODE_TITLES[it] ?: it }, enabled = editable, modifier = Modifier.width(UiLength.Percent(100f)))
    }
    val mode = snapshot.getString("gameMode")
    Field("Мой режим") {
        Dropdown(GAME_MODES, mode, { next ->
            WorldSettingsClient.change("Мой режим: ${GAME_MODE_TITLES[next]}", null,
                tag { putString("gameMode", mode) }, tag { putString("gameMode", next) })
        }, label = { GAME_MODE_TITLES[it] ?: it }, enabled = editable, modifier = Modifier.width(UiLength.Percent(100f)))
    }
}

@Composable
private fun SpawnSection(snapshot: CompoundTag, editable: Boolean) {
    val x = snapshot.getInt("spawnX")
    val y = snapshot.getInt("spawnY")
    val z = snapshot.getInt("spawnZ")
    val angle = snapshot.getFloat("spawnAngle")
    fun before() = tag { putInt("spawnX", x); putInt("spawnY", y); putInt("spawnZ", z); putFloat("spawnAngle", angle) }
    fun set(title: String, nx: Int, ny: Int, nz: Int, na: Float) {
        WorldSettingsClient.change(title, null, before(), tag { putInt("spawnX", nx); putInt("spawnY", ny); putInt("spawnZ", nz); putFloat("spawnAngle", na) })
    }
    Field("X") { CommitNumber(x.toDouble(), 0, editable) { set("Спавн X", it.toInt(), y, z, angle) } }
    Field("Y") { CommitNumber(y.toDouble(), 0, editable) { set("Спавн Y", x, it.toInt(), z, angle) } }
    Field("Z") { CommitNumber(z.toDouble(), 0, editable) { set("Спавн Z", x, y, it.toInt(), angle) } }
    Field("Поворот") { CommitNumber(angle.toDouble(), 1, editable) { set("Спавн: поворот", x, y, z, it.toFloat()) } }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        Button("С камеры", {
            val (eye, yaw, _) = EditorCamera.pose()
            set("Спавн с камеры", Math.floor(eye.x).toInt(), Math.floor(eye.y).toInt(), Math.floor(eye.z).toInt(), yaw)
        }, enabled = editable, variant = UiButtonVariant.GHOST)
        Button("С игрока", {
            Minecraft.getInstance().player?.let { set("Спавн с игрока", it.blockX, it.blockY, it.blockZ, it.yRot) }
        }, enabled = editable, variant = UiButtonVariant.GHOST)
        Button("Лететь", {
            EditorCamera.lookFrom(net.minecraft.world.phys.Vec3(x + 0.5, y + 1.6, z + 0.5), angle, 20f)
        }, variant = UiButtonVariant.GHOST)
    }
    Field("Радиус") {
        val radius = WorldSettingsClient.rule(snapshot, "spawnRadius")?.toIntOrNull() ?: 10
        CommitNumber(radius.toDouble(), 0, editable) {
            WorldSettingsClient.changeRule("Радиус спавна", "spawnRadius", radius.toString(), it.toInt().coerceAtLeast(0).toString())
        }
    }
}

@Composable
private fun BorderSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val bx = snapshot.getDouble("borderX")
    val bz = snapshot.getDouble("borderZ")
    val size = snapshot.getDouble("borderSize")
    fun before() = tag { putDouble("borderX", bx); putDouble("borderZ", bz); putDouble("borderSize", size) }
    fun set(title: String, x: Double, z: Double, s: Double) {
        WorldSettingsClient.change(title, null, before(), tag { putDouble("borderX", x); putDouble("borderZ", z); putDouble("borderSize", s) })
    }
    Field("Центр X") { CommitNumber(bx, 1, editable) { set("Граница: центр X", it, bz, size) } }
    Field("Центр Z") { CommitNumber(bz, 1, editable) { set("Граница: центр Z", bx, it, size) } }
    Field("Размер") { CommitNumber(size, 0, editable) { set("Граница: размер", bx, bz, it) } }
    if (size >= 59_999_000.0) Text("Граница не ограничивает мир", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        Button("Центр с камеры", {
            val (eye, _, _) = EditorCamera.pose()
            set("Граница: центр с камеры", Math.floor(eye.x) + 0.5, Math.floor(eye.z) + 0.5, size)
        }, enabled = editable, variant = UiButtonVariant.GHOST)
        Button("Убрать", { set("Граница убрана", 0.0, 0.0, 59_999_968.0) }, enabled = editable, variant = UiButtonVariant.GHOST)
    }
}

@Composable
private fun RulesSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val query = WorldPanelState.ruleQuery.trim().lowercase(Locale.ROOT)
    TextField(WorldPanelState.ruleQuery, { WorldPanelState.ruleQuery = it }, placeholder = "Поиск правила…", modifier = Modifier.width(UiLength.Percent(100f)))
    val rules = snapshot.getList("rules", 10)
    val groups = LinkedHashMap<String, MutableList<CompoundTag>>()
    for (i in 0 until rules.size) {
        val item = rules.getCompound(i)
        val key = item.getString("key")
        if (query.isNotEmpty() && !key.lowercase(Locale.ROOT).contains(query) && !ruleTitle(key).lowercase(Locale.ROOT).contains(query)) continue
        val category = item.getString("categoryName").let { if (I18n.exists(it)) I18n.get(it) else item.getString("category") }
        groups.getOrPut(category) { ArrayList() } += item
    }
    val changed = (0 until rules.size).count { rules.getCompound(it).let { r -> r.getString("value") != r.getString("default") } }
    Text("Изменено от стандартных: $changed", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    for ((category, items) in groups) {
        Text(category, modifier = Modifier.padding(0f, 3f, 0f, 0f).textStyle(UiTextRole.BODY).fontStyle(bold = true).foreground(colors.accent))
        for (item in items.sortedBy { ruleTitle(it.getString("key")) }) RuleRow(item, editable)
    }
    if (groups.isEmpty()) Text("Ничего не найдено", modifier = Modifier.foreground(colors.textMuted))
}

@Composable
private fun RuleRow(item: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val key = item.getString("key")
    val value = item.getString("value")
    val default = item.getString("default")
    val title = ruleTitle(key)
    val modified = value != default
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
        Column(modifier = Modifier.grow(1f).gap(0f)) {
            Text(title, modifier = Modifier.textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS).foreground(if (modified) colors.text else colors.textMuted))
            Text(key, modifier = Modifier.textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS).foreground(withAlpha(colors.textMuted, 0xA0)))
        }
        if (item.getBoolean("bool")) {
            Checkbox(value == "true", { checked -> WorldSettingsClient.changeRule("$title: ${if (checked) "вкл" else "выкл"}", key, value, checked.toString()) }, enabled = editable)
        } else {
            Box(modifier = Modifier.width(UiLength.Px(52f))) {
                CommitNumber(value.toDoubleOrNull() ?: 0.0, 0, editable) { WorldSettingsClient.changeRule("$title: ${it.toInt()}", key, value, it.toInt().toString()) }
            }
        }
        Box(
            modifier = Modifier.padding(2f).borderRadius(2f).cursor(if (modified && editable) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
                .hovered { background(colors.surfaceHover) }
                .onClick { if (modified && editable) WorldSettingsClient.changeRule("$title: по умолчанию", key, value, default) },
        ) {
            Icon("undo", 8f, if (modified) colors.textMuted else withAlpha(colors.textMuted, 0x30))
        }
    }
}

@Composable
private fun PresetsSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    var saving by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var withTime by remember { mutableStateOf(true) }
    var withWeather by remember { mutableStateOf(true) }
    var withDifficulty by remember { mutableStateOf(false) }
    var withRules by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val presets = snapshot.getList("presets", 8)
    if (presets.isEmpty()) Text("Пресетов пока нет", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    for (i in 0 until presets.size) {
        val preset = presets.getString(i)
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(3f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(preset, modifier = Modifier.grow(1f).textOverflow(UiTextOverflow.ELLIPSIS))
            Button("Применить", { WorldSettingsClient.action(WorldSettingsApplyPacket.APPLY_PRESET, preset) }, enabled = editable, variant = UiButtonVariant.SECONDARY)
            IconButton("copy", "Копировать команду") { Minecraft.getInstance().keyboardHandler.clipboard = "world_preset \"$preset\"" }
            IconButton("delete", "Удалить") { if (editable) deleting = preset }
        }
    }
    Button("+ Сохранить текущие…", { name = ""; saving = true }, enabled = editable, variant = UiButtonVariant.GHOST)
    Text("В .sme: world_preset \"имя\" · world_time_speed 2", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    Dialog(saving, { saving = false }, {
        val data = CompoundTag()
        if (withTime) {
            data.putLong("time", snapshot.getLong("time"))
            data.putDouble("timeSpeed", snapshot.getDouble("timeSpeed"))
        }
        if (withWeather) {
            data.putString("weather", snapshot.getString("weather"))
            data.putInt("weatherTime", 0)
        }
        if (withDifficulty) data.putString("difficulty", snapshot.getString("difficulty"))
        val rules = CompoundTag()
        val list = snapshot.getList("rules", 10)
        for (k in 0 until list.size) {
            val rule = list.getCompound(k)
            val key = rule.getString("key")
            val cycle = key == "doDaylightCycle" && withTime || key == "doWeatherCycle" && withWeather
            if (cycle || withRules && rule.getString("value") != rule.getString("default")) rules.putString(key, rule.getString("value"))
        }
        if (!rules.isEmpty) data.put("rules", rules)
        if (name.isNotBlank()) WorldSettingsClient.action(WorldSettingsApplyPacket.SAVE_PRESET, name.trim(), data)
        saving = false
    }, title = "Сохранить пресет мира", confirmText = "Сохранить") {
        Column(modifier = Modifier.gap(3f).width(UiLength.Px(200f))) {
            TextField(name, { name = it }, placeholder = "Ночь в грозу", modifier = Modifier.width(UiLength.Percent(100f)))
            Checkbox(withTime, { withTime = it }, label = "Время, скорость и цикл")
            Checkbox(withWeather, { withWeather = it }, label = "Погода и её смена")
            Checkbox(withDifficulty, { withDifficulty = it }, label = "Сложность")
            Checkbox(withRules, { withRules = it }, label = "Изменённые правила игры")
        }
    }
    Dialog(deleting != null, { deleting = null }, {
        deleting?.let { WorldSettingsClient.action(WorldSettingsApplyPacket.DELETE_PRESET, it) }
        deleting = null
    }, title = "Удалить пресет «${deleting ?: ""}»?", confirmText = "Удалить", danger = true)
}

@Composable
private fun InfoSection(snapshot: CompoundTag, editable: Boolean) {
    val colors = LocalUiTheme.current.colors
    val info = snapshot.getCompound("info")
    var confirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    val lines = listOf(
        "Мир" to info.getString("level"),
        "Сид" to info.getLong("seed").toString(),
        "Измерение" to info.getString("dimension"),
        "Игроков" to info.getInt("players").toString(),
        "Сущностей" to info.getInt("entities").toString(),
        "Враждебных" to info.getInt("hostile").toString(),
        "Животных" to info.getInt("animals").toString(),
        "Предметов" to info.getInt("items").toString(),
    )
    for ((label, value) in lines) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Text(label, modifier = Modifier.width(UiLength.Px(62f)).textStyle(UiTextRole.BODY).foreground(colors.textMuted))
            Text(value, modifier = Modifier.grow(1f).textStyle(UiTextRole.BODY).textOverflow(UiTextOverflow.ELLIPSIS))
            if (label == "Сид") IconButton("copy", "Копировать") { Minecraft.getInstance().keyboardHandler.clipboard = value }
        }
    }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(2f)) {
        Button("Убрать враждебных", { confirm = "hostile" to "Удалить всех враждебных мобов без имени?" }, enabled = editable, variant = UiButtonVariant.GHOST)
        Button("Убрать животных", { confirm = "animals" to "Удалить всех мирных мобов без имени?" }, enabled = editable, variant = UiButtonVariant.GHOST)
    }
    Button("Убрать предметы и опыт", { confirm = "items" to "Удалить все выброшенные предметы и сферы опыта?" }, enabled = editable, variant = UiButtonVariant.GHOST)
    Text("NPC и мобы с именем не трогаются. Уборку нельзя отменить.", modifier = Modifier.textStyle(UiTextRole.CAPTION).foreground(colors.textMuted))
    Dialog(confirm != null, { confirm = null }, {
        confirm?.let { WorldSettingsClient.action(WorldSettingsApplyPacket.CLEANUP, it.first) }
        confirm = null
    }, title = confirm?.second ?: "", confirmText = "Удалить", danger = true)
}

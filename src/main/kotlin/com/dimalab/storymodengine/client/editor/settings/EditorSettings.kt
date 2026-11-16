package com.dimalab.storymodengine.client.editor.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorSession
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.ContentBrowserView
import com.dimalab.storymodengine.client.editor.assets.EditorDrawer
import com.dimalab.storymodengine.client.editor.dock.DockPresets
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.props.SmeOption
import com.dimalab.storymodengine.client.editor.props.SmeProperty
import com.dimalab.storymodengine.client.editor.props.SmePropertyKind
import com.dimalab.storymodengine.client.editor.viewport.CameraPreview
import com.dimalab.storymodengine.client.editor.viewport.CameraPreviewSize
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.ui.UiDensity
import com.dimalab.storymodengine.client.ui.UiScale
import com.dimalab.storymodengine.client.vfx.debug.VfxDebug
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Files

object EditorSettings {

    var groupSequences by mutableStateOf(true)
        private set
    var showHelpers by mutableStateOf(true)
    var autoIndex by mutableStateOf(true)
    var language by mutableStateOf("ru_ru")
    var projectNamespace by mutableStateOf("storymodengine")

    private var loaded = false

    private val file get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_settings.json")

    fun applyGroupSequences(value: Boolean) {
        if (groupSequences == value) return
        groupSequences = value
        save()
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
    }

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        try {
            if (!Files.exists(file)) return
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            groupSequences = json.get("groupSequences")?.asBoolean ?: true
            showHelpers = json.get("showHelpers")?.asBoolean ?: true
            autoIndex = json.get("autoIndex")?.asBoolean ?: true
            language = json.get("language")?.asString ?: "ru_ru"
            projectNamespace = json.get("projectNamespace")?.asString ?: "storymodengine"
            json.get("drawerFraction")?.asFloat?.let { EditorDrawer.fraction = it.coerceIn(0.2f, 0.9f) }
            json.get("tileSize")?.asFloat?.let { ContentBrowserView.tileSize = it.coerceIn(32f, 96f) }
            json.get("listMode")?.asBoolean?.let { ContentBrowserView.listMode = it }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not read editor settings: {}", e.toString())
        }
    }

    fun save() {
        if (!loaded) return
        try {
            val json = JsonObject()
            json.addProperty("groupSequences", groupSequences)
            json.addProperty("showHelpers", showHelpers)
            json.addProperty("autoIndex", autoIndex)
            json.addProperty("language", language)
            json.addProperty("projectNamespace", projectNamespace)
            json.addProperty("drawerFraction", EditorDrawer.fraction)
            json.addProperty("tileSize", ContentBrowserView.tileSize)
            json.addProperty("listMode", ContentBrowserView.listMode)
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(json))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not save editor settings: {}", e.toString())
        }
    }

    private fun bool(id: String, label: String, category: String, tooltip: String?, get: () -> Boolean, set: (Boolean) -> Unit, default: Boolean, badge: String? = null) =
        SmeProperty(
            badge = badge,
            id = id,
            label = label,
            category = category,
            kind = SmePropertyKind.BOOL,
            tooltip = tooltip,
            get = { get() },
            set = { value -> set(value as? Boolean ?: false); save() },
            default = { default },
        )

    private fun number(
        id: String,
        label: String,
        category: String,
        tooltip: String?,
        min: Double,
        max: Double,
        step: Double,
        decimals: Int,
        get: () -> Double,
        set: (Double) -> Unit,
        default: Double,
    ) = SmeProperty(
        id = id,
        label = label,
        category = category,
        kind = SmePropertyKind.NUMBER,
        tooltip = tooltip,
        min = min,
        max = max,
        step = step,
        decimals = decimals,
        get = { get() },
        set = { value -> set((value as? Double) ?: return@SmeProperty); save() },
        default = { default },
    )

    private fun choice(
        id: String,
        label: String,
        category: String,
        options: List<SmeOption>,
        get: () -> String,
        set: (String) -> Unit,
        default: String,
    ) = SmeProperty(
        id = id,
        label = label,
        category = category,
        kind = SmePropertyKind.CHOICE,
        options = options,
        get = { get() },
        set = { value -> set(value as? String ?: return@SmeProperty); save() },
        default = { default },
    )

    private fun action(id: String, label: String, category: String, caption: String = "Выполнить", run: () -> Unit) =
        SmeProperty(id = id, label = label, category = category, kind = SmePropertyKind.ACTION, placeholder = caption, action = run)

    fun properties(): List<SmeProperty> {
        ensureLoaded()
        val list = ArrayList<SmeProperty>()

        list += choice(
            "ui.density", "Плотность", INTERFACE,
            listOf(SmeOption(UiDensity.COMFORTABLE.name, "Просторная"), SmeOption(UiDensity.COMPACT.name, "Плотная")),
            { EditorSession.density.name },
            { value -> EditorSession.density = runCatching { UiDensity.valueOf(value) }.getOrDefault(UiDensity.COMFORTABLE); EditorLayout.save() },
            UiDensity.COMFORTABLE.name,
        )
        list += number(
            "ui.scale", "Масштаб UI, %", INTERFACE, "Масштаб всего интерфейса движка",
            UiScale.MIN.toDouble() * 100.0, UiScale.MAX.toDouble() * 100.0, 5.0, 0,
            { UiScale.percent().toDouble() }, { value -> UiScale.set((value / 100.0).toFloat()) }, 100.0,
        )
        list += choice(
            "ui.language", "Язык интерфейса", INTERFACE,
            LANGUAGES.map { SmeOption(it.first, it.second) },
            { language },
            { value -> language = value },
            "ru_ru",
        )
        list += bool("ui.lockLayout", "Заблокировать раскладку", INTERFACE, "Сплиттеры и перетаскивание вкладок отключаются", { EditorLayout.locked }, { EditorLayout.locked = it; EditorLayout.save() }, false)
        list += action("ui.resetLayout", "Сбросить раскладку", INTERFACE, "Сбросить") { EditorLayout.reset() }
        for (name in DockPresets.builtin) {
            list += action("ui.preset.$name", "Раскладка: $name", INTERFACE, "Применить") { DockPresets.apply(name) }
        }

        list += number(
            "viewport.cameraSpeed", "Скорость камеры", VIEWPORT, "Блоков в секунду при полёте",
            1.0, 96.0, 1.0, 1, { EditorCamera.speed }, { EditorCamera.setSpeed(it) }, 8.0,
        )
        list += bool("viewport.snap", "Привязка к сетке", VIEWPORT, null, { EditorViewport.snapEnabled }, { if (it != EditorViewport.snapEnabled) EditorViewport.toggleSnap() }, false)
        list += number("viewport.snapTranslation", "Шаг позиции", VIEWPORT, null, 0.05, 8.0, 0.05, 2, { EditorViewport.snapTranslation }, { EditorViewport.setTranslationSnap(it) }, 0.5)
        list += number("viewport.snapRotation", "Шаг поворота, °", VIEWPORT, null, 1.0, 90.0, 1.0, 0, { EditorViewport.snapRotation }, { EditorViewport.setRotationSnap(it) }, 15.0)
        list += bool("viewport.localSpace", "Локальное пространство гизмо", VIEWPORT, "Клавиша T", { EditorViewport.localSpace }, { EditorViewport.localSpace = it }, false)
        list += bool("viewport.pivotCenter", "Пивот по центру выделения", VIEWPORT, null, { EditorViewport.pivotCenter }, { EditorViewport.pivotCenter = it }, true)
        list += bool("viewport.surfaceSnap", "Прилипание к поверхности", VIEWPORT, null, { EditorViewport.surfaceSnap }, { EditorViewport.surfaceSnap = it }, false)
        list += bool("viewport.gameView", "Игровой вид", VIEWPORT, "Скрывает помощники редактора, клавиша G", { EditorViewport.gameView }, { EditorViewport.gameView = it }, false)
        list += bool("viewport.cameraPreview", "Предпросмотр камеры", VIEWPORT, "Картинка в картинке для выбранного актёра-камеры", { CameraPreview.enabled }, { CameraPreview.enabled = it }, true)
        list += choice(
            "viewport.previewSize", "Размер предпросмотра", VIEWPORT,
            CameraPreviewSize.values().map { SmeOption(it.name, it.title) },
            { CameraPreview.size.name },
            { value -> CameraPreview.size = runCatching { CameraPreviewSize.valueOf(value) }.getOrDefault(CameraPreviewSize.MEDIUM) },
            CameraPreviewSize.MEDIUM.name,
        )

        list += bool("content.groupSequences", "Объединять кадры текстур", CONTENT, "compass_00…compass_31 показываются одной анимированной плиткой", { groupSequences }, { applyGroupSequences(it) }, true)
        list += number("content.tileSize", "Размер плиток", CONTENT, null, 32.0, 96.0, 4.0, 0, { ContentBrowserView.tileSize.toDouble() }, { ContentBrowserView.tileSize = it.toFloat() }, 48.0)
        list += bool("content.listMode", "Список вместо сетки", CONTENT, null, { ContentBrowserView.listMode }, { ContentBrowserView.listMode = it }, false)
        list += number("content.drawerHeight", "Высота ящика, %", CONTENT, "Доля высоты редактора", 20.0, 90.0, 5.0, 0, { EditorDrawer.fraction * 100.0 }, { EditorDrawer.fraction = (it / 100.0).toFloat() }, 42.0)
        list += action("content.refresh", "Обновить индекс ассетов", CONTENT, "Обновить") {
            AssetIndex.invalidate()
            AssetIndex.ensureBuilt()
        }
        list += action("content.openPack", "Открыть папку ресурспака", CONTENT, "Открыть") {
            com.dimalab.storymodengine.client.editor.assets.AssetImport.openPackFolder()
        }

        list += bool("vfx.debug", "Отладка VFX", VFX, "HUD со статистикой и габаритами эффектов", { VfxDebug.enabled }, { VfxDebug.enabled = it }, false)
        list += bool(
            "postfx.enabled", "Эффекты экрана", VFX, "Постобработка кадра шейдерами; выключено — узлы рисуются заливкой поверх интерфейса",
            { com.dimalab.storymodengine.client.postfx.PostFxCapabilities.enabled },
            { com.dimalab.storymodengine.client.postfx.PostFxCapabilities.enabled = it },
            true,
        )
        list += bool(
            "postfx.hideHud", "Скрывать интерфейс игры во время эффектов", VFX,
            "Хотбар, здоровье, прицел и чат прячутся, пока играет эффект экрана; субтитры и HUD движка остаются. " +
                "Пресет может переопределить это полем hideHud",
            { com.dimalab.storymodengine.client.postfx.PostFxCapabilities.hideHud },
            { com.dimalab.storymodengine.client.postfx.PostFxCapabilities.hideHud = it },
            true,
        )
        list += choice(
            "postfx.insertion", "Точка врезки постобработки", VFX,
            listOf(
                SmeOption("auto", "Автоматически"),
                SmeOption(com.dimalab.storymodengine.client.postfx.PostFxMode.WORLD_PASS.name, "Сразу после мира"),
                SmeOption(com.dimalab.storymodengine.client.postfx.PostFxMode.AFTER_COMPOSITE.name, "После композита, перед интерфейсом"),
            ),
            { com.dimalab.storymodengine.client.postfx.PostFxCapabilities.forced?.name ?: "auto" },
            { value ->
                com.dimalab.storymodengine.client.postfx.PostFxCapabilities.forced =
                    runCatching { com.dimalab.storymodengine.client.postfx.PostFxMode.valueOf(value) }.getOrNull()
            },
            "auto",
        )

        list += bool(
            "player.model", "Модель игрока как у NPC", PLAYER, "Игроки и куклы записей рисуются glTF-моделью с анимациями; выключено — ванильная модель",
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.enabled },
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.enabled = it },
            true,
        )
        list += bool(
            "player.firstPerson", "Тело от первого лица", PLAYER, "Как мод First Person Model: вместо ванильных рук видно тело, руки и ноги модели",
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.firstPerson },
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.firstPerson = it },
            true,
        )
        list += number(
            "player.backOffset", "Отступ тела назад", PLAYER, "Блоков за камерой по направлению корпуса; присед и транспорт сдвигаются на ту же разницу",
            0.0, 1.0, 0.01, 2,
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.backOffset },
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.backOffset = it },
            com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.DEFAULT_BACK_OFFSET,
        )
        list += bool(
            "player.locomotion", "Продвинутая локомоция (ALS)", PLAYER,
            "Экспериментально. Направленные шаги, разворот на месте, старты и стопы, наклоны, IK ног и залезание на уступы — у игроков и NPC с моделью игрока; выключено — прежняя анимация ходьбы",
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.advancedLocomotion },
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.advancedLocomotion = it },
            false,
            badge = "Experimental",
        )
        list += choice(
            "player.rotationMode", "Режим поворота тела", PLAYER,
            listOf(
                SmeOption("0", "По взгляду"),
                SmeOption("1", "По движению"),
            ),
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.rotationMode.toString() },
            { value ->
                com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.rotationMode = value.toIntOrNull() ?: 0
                com.dimalab.storymodengine.client.model.locomotion.LocomotionEvents.sendState()
            },
            "0",
        )
        list += bool(
            "player.footIk", "IK ног", PLAYER, "Ступни встают на ступеньки и плиты, таз опускается, стопы не скользят",
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.footIk },
            { com.dimalab.storymodengine.client.playermodel.PlayerModelSettings.footIk = it },
            true,
        )

        list += bool(
            "video.autoDownload", "Скачивать FFmpeg автоматически", VIDEO,
            "При первом видео движок один раз скачивает декодер FFmpeg под вашу систему (около 25 МБ) с Maven Central; выключено — видео не воспроизводится, пока FFmpeg не скачан",
            { com.dimalab.storymodengine.client.video.VideoSettings.autoDownloadFfmpeg },
            { com.dimalab.storymodengine.client.video.VideoSettings.autoDownloadFfmpeg = it },
            true,
        )
        list += action("video.download", "Скачать FFmpeg сейчас", VIDEO, "Скачать") {
            com.dimalab.storymodengine.client.video.backend.FfmpegRuntime.retry()
        }

        return list
    }

    private val LANGUAGES = listOf(
        "ru_ru" to "Русский",
        "en_us" to "English",
        "de_de" to "Deutsch",
        "fr_fr" to "Français",
        "es_es" to "Español",
        "pt_br" to "Português (Brasil)",
        "pl_pl" to "Polski",
        "uk_ua" to "Українська",
        "zh_cn" to "简体中文",
        "ja_jp" to "日本語",
    )

    private const val INTERFACE = "Интерфейс"
    private const val VIEWPORT = "Вьюпорт"
    private const val CONTENT = "Контент"
    private const val VFX = "VFX"
    private const val PLAYER = "Игрок"
    private const val VIDEO = "Видео"
}

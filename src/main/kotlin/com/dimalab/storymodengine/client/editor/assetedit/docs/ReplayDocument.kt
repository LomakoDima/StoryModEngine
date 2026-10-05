package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.replay.ReplayRecorder
import com.dimalab.storymodengine.client.replay.TakeLibrary
import com.dimalab.storymodengine.common.replay.format.TakeSummary
import net.minecraft.client.Minecraft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReplayDocument(entry: AssetEntry) : AssetDocument(entry) {

    var summary by mutableStateOf<TakeSummary?>(null)
        private set

    var readError by mutableStateOf<String?>(null)
        private set

    var size = 0L
        private set

    var packId = ""
        private set

    override fun read() {
        TakeLibrary.invalidate(entry.id)
        val resource = Minecraft.getInstance().resourceManager.getResource(entry.id)
        packId = resource.map { it.sourcePackId() }.orElse("?")
        size = resource.map { r -> runCatching { r.open().use { it.readAllBytes().size.toLong() } }.getOrDefault(0L) }.orElse(0L)
        summary = TakeLibrary.summary(entry.id)
        readError = if (summary == null) TakeLibrary.summaryError(entry.id) ?: "файл не найден" else null
    }

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> {
        val lines = ArrayList<Pair<String, String>>()
        val current = summary
        if (current == null) {
            lines += "Состояние" to "не читается: ${readError ?: "?"}"
            lines += "Пак" to packId
            return lines
        }
        val header = current.header
        lines += "Длительность" to "${ReplayRecorder.format(header.durationTicks)} (${header.durationTicks} тиков)"
        lines += "Актёров" to current.actors.size.toString()
        lines += "Игроков" to current.actors.count { it.player }.toString()
        lines += "Записал" to header.recorder.ifBlank { "?" }
        if (header.recordedAt > 0) lines += "Дата" to SimpleDateFormat("dd.MM.yyyy HH:mm:ss").format(Date(header.recordedAt))
        lines += "Измерение" to header.dimension
        lines += "Точка записи" to String.format(Locale.ROOT, "%.1f %.1f %.1f, поворот %.0f°", header.originX, header.originY, header.originZ, header.originYaw)
        lines += "Радиус" to String.format(Locale.ROOT, "%.0f блоков", header.radius)
        lines += "Модов при записи" to header.mods.size.toString()
        lines += "Размер" to if (size >= 1024 * 1024) String.format(Locale.ROOT, "%.1f МБ", size / 1048576.0) else "${size / 1024} КБ"
        lines += "Пак" to packId
        return lines
    }
}

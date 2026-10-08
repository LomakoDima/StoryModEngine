package com.dimalab.storymodengine.client.replay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.EditorEntry
import com.dimalab.storymodengine.client.editor.EditorSession
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneSession
import com.dimalab.storymodengine.client.editor.cutscene.TakeClipJson
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.replay.format.SmeReplay
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation

object ReplayRecordFlow {

    private const val COUNTDOWN_TICKS = 60
    private const val REOPEN_DELAY_TICKS = 4

    var dialogOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var radius by mutableStateOf(ReplayRecorder.DEFAULT_RADIUS.toFloat())
    var countdown by mutableStateOf(true)
    var addToCutscene by mutableStateOf(true)

    var countdownLeft by mutableStateOf(0)
        private set

    private var fromEditor = false
    private var targetCutscene: ResourceLocation? = null
    private var pendingName: String? = null
    private var reopenIn = -1
    private var reopenTake: ResourceLocation? = null

    val cutsceneOpen: Boolean get() = CutsceneEditing.document?.editable == true

    fun open() {
        name = "take_" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("MMdd_HHmm"))
        dialogOpen = true
    }

    fun fileName(): String = ReplayRecorder.sanitize(name.ifBlank { "take" })

    fun exists(): Boolean = ProjectPack.contains(idFor(fileName()))

    private fun idFor(file: String): ResourceLocation =
        ResourceLocation(ReplayRecorder.NAMESPACE, "${SmeReplay.FOLDER}/$file.${SmeReplay.EXTENSION}")

    fun confirm() {
        if (ReplayRecorder.active) {
            EditorNotifications.error("Запись уже идёт", "Остановите её клавишей F9")
            return
        }
        val file = fileName()
        dialogOpen = false
        fromEditor = Minecraft.getInstance().screen != null
        targetCutscene = if (addToCutscene && cutsceneOpen) CutsceneEditing.document?.entry?.id else null
        pendingName = file
        CutsceneEditing.prepareForRender()
        EditorSession.closeEditor()
        if (countdown) {
            countdownLeft = COUNTDOWN_TICKS
        } else {
            begin()
        }
    }

    fun cancelCountdown() {
        if (countdownLeft > 0) {
            countdownLeft = 0
            pendingName = null
            if (fromEditor) EditorEntry.open()
        }
    }

    private fun begin() {
        val file = pendingName ?: return
        pendingName = null
        val error = ReplayRecorder.start(radius.toDouble(), file)
        val player = Minecraft.getInstance().player
        if (error != null) {
            player?.displayClientMessage(net.minecraft.network.chat.Component.literal("Не удалось начать запись: $error"), false)
            if (fromEditor) EditorEntry.open()
        } else {
            player?.displayClientMessage(net.minecraft.network.chat.Component.literal("Запись «$file» идёт — F9, чтобы остановить и сохранить"), true)
        }
    }

    fun tick() {
        if (countdownLeft > 0) {
            if (Minecraft.getInstance().screen != null && Minecraft.getInstance().screen !is net.minecraft.client.gui.screens.ChatScreen) return
            countdownLeft--
            if (countdownLeft == 0) begin()
        }
        if (reopenIn > 0) {
            reopenIn--
            if (reopenIn == 0) openTake()
        }
    }

    fun saved(id: ResourceLocation) {
        val returning = fromEditor
        fromEditor = false
        val cutscene = targetCutscene
        targetCutscene = null
        if (!returning) return
        reopenTake = id
        EditorEntry.open()
        reopenIn = REOPEN_DELAY_TICKS
        if (cutscene != null) addToCutscene(cutscene, id)
    }

    private fun openTake() {
        val id = reopenTake ?: return
        reopenTake = null
        val name = id.path.substringAfterLast('/').removeSuffix(".${SmeReplay.EXTENSION}")
        EditorDocuments.openEditor(AssetEntry(id, AssetKind.REPLAY, AssetSource.RESOURCE_PACK, ProjectPack.ID, name, "${SmeReplay.FOLDER}/${id.namespace}"))
    }

    private fun addToCutscene(cutscene: ResourceLocation, take: ResourceLocation) {
        val document = CutsceneEditing.document ?: return
        if (document.entry.id != cutscene || !document.editable) return
        val summary = TakeLibrary.summary(take) ?: return
        val clip = JsonObject()
        val start = CutsceneSession.round(CutsceneEditing.time(), 1000f)
        val seconds = CutsceneSession.round(summary.header.durationTicks / 20f, 1000f)
        clip.addProperty("take", take.toString())
        clip.addProperty("start", start)
        clip.addProperty("duration", seconds)
        clip.addProperty("offset", 0f)
        clip.addProperty("placement", "world")
        clip.add("pivot", TakeClipJson.pivot(summary.header))
        clip.addProperty("blocks", true)
        clip.addProperty("sounds", true)
        clip.addProperty("particles", true)
        clip.addProperty("environment", false)
        clip.addProperty("hideLive", true)
        clip.addProperty("volume", 1f)
        val root = document.root
        val takes = root.get("takes")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray().also { root.add("takes", it) }
        takes.add(clip)
        val duration = root.get("duration")?.asFloat ?: 0f
        if (start + seconds > duration) root.addProperty("duration", start + seconds)
        document.edited()
        EditorNotifications.success("Запись добавлена", "Клип на дорожке «Записи» с ${"%.2f".format(start)} с")
    }
}

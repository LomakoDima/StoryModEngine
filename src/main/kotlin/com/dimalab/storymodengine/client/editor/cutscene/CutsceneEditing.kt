package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.cinematic.ClientCutscenePlayer
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.dock.DockTabs
import com.dimalab.storymodengine.client.editor.dock.EditorLayout
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.editor.viewport.EditorCamera
import com.dimalab.storymodengine.client.editor.viewport.EditorViewport
import com.dimalab.storymodengine.client.editor.viewport.EditorWorldOps
import com.dimalab.storymodengine.common.actor.ActorKind
import com.dimalab.storymodengine.common.actor.SmeActorEntity
import com.dimalab.storymodengine.common.cinematic.CutsceneCameraEvaluator
import com.dimalab.storymodengine.common.cinematic.CutsceneContext
import com.dimalab.storymodengine.common.cinematic.CutsceneDefinition
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneAnchor
import com.dimalab.storymodengine.common.cinematic.state.CameraState
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.client.Minecraft
import org.joml.Vector3f
import kotlin.math.floor

object CutsceneEditing {

    const val PANEL = "sequencer"
    const val TICKS_PER_SECOND = 20f
    private const val LENS_OWNER = "cutscene_editor"

    var document by mutableStateOf<CutsceneDocument?>(null)
        private set
    var session by mutableStateOf<CutsceneSession?>(null)
        private set

    var playing by mutableStateOf(false)
    var lookThrough by mutableStateOf(false)
        private set
    var showPath by mutableStateOf(true)
    var previewWorld by mutableStateOf(true)
    var closePending by mutableStateOf(false)

    private var afterClose: (() -> Unit)? = null
    private var previewActive = false
    private var previewedEffects = false
    private var lastPreviewTick = -1
    private var lastNanos = 0L
    private var contextFor: CutsceneDefinition? = null
    private var context: CutsceneContext? = null

    fun open(entry: AssetEntry) {
        val current = document
        if (current != null && current.entry.key == entry.key) {
            showPanel()
            return
        }
        if (current != null) {
            requestClose { open(entry) }
            return
        }
        val opened = AssetDocuments.acquire(entry) as? CutsceneDocument
        if (opened == null) {
            AssetDocuments.release(entry.key)
            return
        }
        document = opened
        val created = CutsceneSession(opened).also { it.load() }
        session = created
        opened.beforeWrite = {
            created.exportState()
            if (lookThrough) CutsceneThumbnails.capture()?.let { png -> opened.thumbnails[opened.current] = png }
        }
        playing = false
        showPanel()
        EngineLog.channel("Editor").info("Катсцена {} открыта в секвенсере", opened.cutsceneId)
    }

    fun showPanel() {
        EditorLayout.openPanel(PANEL)
        EditorLayout.activate(DockTabs.panel(PANEL))
    }

    fun requestClose(after: (() -> Unit)? = null) {
        val current = document
        if (current != null && current.dirty) {
            afterClose = after
            closePending = true
            return
        }
        close()
        after?.invoke()
    }

    fun resolveClose(save: Boolean) {
        closePending = false
        val current = document ?: return
        if (save) current.save() else current.revert()
        close()
        val after = afterClose
        afterClose = null
        after?.invoke()
    }

    fun cancelClose() {
        closePending = false
        afterClose = null
    }

    fun close() {
        changeLookThrough(false)
        playing = false
        endPreview()
        val current = document ?: return
        document = null
        session = null
        contextFor = null
        context = null
        AssetDocuments.release(current.entry.key)
    }

    fun togglePlay() {
        val timeline = session?.timeline ?: return
        if (!playing && timeline.currentTime >= timeline.workAreaEnd - 1e-4f) timeline.followPlayhead(0f)
        playing = !playing
        lastNanos = 0L
        if (playing) {
            clearEffects()
            lastPreviewTick = floor(timeline.currentTime * TICKS_PER_SECOND).toInt() - 1
        }
    }

    fun step(direction: Int) {
        val timeline = session?.timeline ?: return
        playing = false
        val tick = Math.round(timeline.currentTime * TICKS_PER_SECOND) + direction
        timeline.seek((tick / TICKS_PER_SECOND).coerceIn(0f, timeline.workAreaEnd))
    }

    fun restart() {
        session?.timeline?.followPlayhead(0f)
        lastNanos = 0L
        clearEffects()
        lastPreviewTick = -1
    }

    fun changeLookThrough(value: Boolean) {
        if (value == lookThrough) return
        if (value) {
            if (document?.compiled == null) return
            if (EditorCamera.active) EditorCamera.resetToPlayer()
            lookThrough = true
        } else {
            lookThrough = false
            ClientCutscenePlayer.editorViewEnd()
            com.dimalab.storymodengine.client.postfx.LensFocus.release(LENS_OWNER)
        }
    }

    fun onRenderTick() {
        val current = session
        if (current == null || !EditorViewport.isOpen) {
            if (lookThrough) changeLookThrough(false)
            com.dimalab.storymodengine.client.postfx.LensFocus.release(LENS_OWNER)
            playing = false
            lastNanos = 0L
            endPreview()
            return
        }
        current.sync()
        current.commitDuration()
        val now = System.nanoTime()
        val delta = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastNanos = now
        val timeline = current.timeline
        if (playing) {
            var time = timeline.currentTime + delta
            val end = timeline.workAreaEnd
            if (time >= end) {
                if (timeline.loop && end > 0f) {
                    time %= end
                } else {
                    time = end
                    playing = false
                }
            }
            timeline.followPlayhead(time)
        }
        preview(timeline.currentTime)
        if (lookThrough) {
            if (EditorCamera.flying) {
                changeLookThrough(false)
                return
            }
            val state = stateAt(timeline.currentTime)
            if (state == null) {
                changeLookThrough(false)
            } else {
                ClientCutscenePlayer.editorView(state)
                com.dimalab.storymodengine.client.postfx.LensFocus.set(LENS_OWNER, focusAt(timeline.currentTime))
            }
        }
    }

    fun time(): Float = session?.timeline?.currentTime ?: 0f

    fun prepareForRender() {
        changeLookThrough(false)
        playing = false
        endPreview()
    }

    private fun preview(seconds: Float) {
        if (com.dimalab.storymodengine.client.render.VideoRenderer.active) return
        val definition = document?.compiled
        if (definition == null || !previewWorld) {
            endPreview()
            return
        }
        val ticks = seconds.coerceAtLeast(0f) * TICKS_PER_SECOND
        val tick = floor(ticks).toInt()
        val timeline = definition.timeline()
        previewActive = true
        com.dimalab.storymodengine.client.cinematic.CutsceneClipApplier.applyEnvironment(timeline.environment(), tick, ticks - tick, !playing)
        com.dimalab.storymodengine.client.cinematic.CutsceneClipApplier.applyPostFx(timeline.postFx(), tick)
        com.dimalab.storymodengine.client.video.CutsceneVideo.apply(timeline.video(), tick, ticks - tick, playing)
        com.dimalab.storymodengine.client.replay.CutsceneTakes.apply(timeline.takes(), tick, playing, document?.frame())
        com.dimalab.storymodengine.client.replay.CutsceneCast.apply(timeline.cast(), tick, playing, document?.frame())
        if (playing) {
            if (tick < lastPreviewTick) clearEffects()
            val ctx = contextOf(definition)
            val from = if (lastPreviewTick < 0) tick else lastPreviewTick + 1
            for (t in from..tick) {
                timeline.audio().evaluate(t, 0f).ifPresent { cue ->
                    com.dimalab.storymodengine.client.cinematic.AudioApplier.play(cue, ctx?.frame())
                }
                if (ctx != null) {
                    for (cue in timeline.vfx().at(t)) {
                        com.dimalab.storymodengine.client.cinematic.VfxCueApplier.apply(cue, ctx)
                        previewedEffects = true
                    }
                }
            }
        }
        lastPreviewTick = tick
    }

    private fun clearEffects() {
        if (!previewedEffects) return
        previewedEffects = false
        com.dimalab.storymodengine.client.cinematic.VfxCueApplier.clear(true)
    }

    private fun endPreview() {
        lastPreviewTick = -1
        clearEffects()
        if (!previewActive) return
        previewActive = false
        com.dimalab.storymodengine.client.cinematic.CutsceneClipApplier.restore()
    }

    fun stateAt(seconds: Float): CameraState? {
        val definition = document?.compiled ?: return null
        val ctx = contextOf(definition) ?: return null
        val ticks = seconds.coerceAtLeast(0f) * TICKS_PER_SECOND
        val tick = floor(ticks).toInt()
        return CutsceneCameraEvaluator.evaluate(definition.timeline(), ctx, tick, ticks - tick)
    }

    fun focusAt(seconds: Float): com.dimalab.storymodengine.common.cinematic.curve.FocusState? {
        val definition = document?.compiled ?: return null
        val ticks = seconds.coerceAtLeast(0f) * TICKS_PER_SECOND
        val tick = floor(ticks).toInt()
        return ClientCutscenePlayer.focusAt(definition.timeline(), tick, ticks - tick)
    }

    fun fadeAt(seconds: Float): Float {
        val definition = document?.compiled ?: return 0f
        val ticks = seconds.coerceAtLeast(0f) * TICKS_PER_SECOND
        val tick = floor(ticks).toInt()
        return CutsceneCameraEvaluator.transitionFade(definition.timeline(), tick, ticks - tick)
    }

    private fun contextOf(definition: CutsceneDefinition): CutsceneContext? {
        if (contextFor === definition) return context
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return null
        val player = minecraft.player ?: return null
        context = CutsceneContext(level, player, emptyMap(), definition.origin(), CutsceneAnchor.RECORDED)
        contextFor = definition
        return context
    }

    fun cameraActors(): List<SmeActorEntity> {
        val level = Minecraft.getInstance().level ?: return emptyList()
        return level.entitiesForRendering().filterIsInstance<SmeActorEntity>()
            .filter { it.isAlive && it.kind() == ActorKind.CAMERA }
            .sortedBy { it.actorName() }
    }

    private fun cameraFor(shotIndex: Int): SmeActorEntity? {
        val bound = session?.cameraBinding(shotIndex)
        if (bound != null) {
            cameraActors().firstOrNull { it.actorName() == bound }?.let { return it }
        }
        val selected = EditorWorldOps.selectedEntity() as? SmeActorEntity
        return selected?.takeIf { it.kind() == ActorKind.CAMERA }
    }

    fun keyFromCamera() {
        val current = session ?: return
        val shotIndex = current.shotAt(current.timeline.currentTime) ?: current.selectedShot
        val actor = cameraFor(shotIndex)
        if (actor == null) {
            EditorNotifications.error(
                "Нет камеры",
                "Привяжите актёра-камеру к кадру ${shotIndex + 1} или выделите камеру во вьюпорте",
            )
            return
        }
        val fov = actor.propDouble("fov").toFloat().takeIf { it > 1f } ?: CutsceneSession.DEFAULT_FOV
        val position = actor.position()
        val pose = CameraPose(Vector3f(position.x.toFloat(), position.y.toFloat(), position.z.toFloat()), actor.yRot, actor.xRot, 0f, fov)
        if (current.captureKey(pose)) log("камеры «${actor.actorName()}»", pose)
    }

    fun keyFromView() {
        val current = session ?: return
        if (lookThrough) return
        val (eye, yaw, pitch) = EditorCamera.pose()
        val fov = Minecraft.getInstance().options.fov().get().toFloat()
        val pose = CameraPose(Vector3f(eye.x.toFloat(), eye.y.toFloat(), eye.z.toFloat()), yaw, pitch, 0f, fov)
        if (current.captureKey(pose)) log("вида редактора", pose)
    }

    private fun log(source: String, pose: CameraPose) {
        val time = session?.timeline?.currentTime ?: 0f
        EngineLog.channel("Editor").info(
            "Ключ из {} в {} с: мир ({}, {}, {}) рыскание {} тангаж {} FOV {}",
            source, CutsceneSession.fmt(time),
            CutsceneSession.fmt(pose.position.x), CutsceneSession.fmt(pose.position.y), CutsceneSession.fmt(pose.position.z),
            CutsceneSession.fmt(pose.yaw), CutsceneSession.fmt(pose.pitch), CutsceneSession.fmt(pose.fov),
        )
        val check = stateAt(time)
        if (check != null) {
            val yawPitch = com.dimalab.storymodengine.api.math.Angles.toYawPitch(check.rotation())
            EngineLog.channel("Editor").info(
                "Рантайм в {} с: мир ({}, {}, {}) рыскание {} тангаж {} FOV {}",
                CutsceneSession.fmt(time),
                CutsceneSession.fmt(check.position().x), CutsceneSession.fmt(check.position().y), CutsceneSession.fmt(check.position().z),
                CutsceneSession.fmt(yawPitch[0]), CutsceneSession.fmt(yawPitch[1]), CutsceneSession.fmt(check.fov()),
            )
        }
    }

    fun originHere(keepWorld: Boolean) {
        val current = session ?: return
        val player = Minecraft.getInstance().player ?: return
        val origin = CutsceneJson.origin(current.document.root)
        current.setOrigin(player.blockX + 0.5f, player.blockY.toFloat(), player.blockZ + 0.5f, origin.yaw(), keepWorld)
    }

    fun playInGame() {
        val current = document ?: return
        if (current.compiled == null) return
        if (current.dirty) current.save()
        changeLookThrough(false)
        playing = false
        endPreview()
        com.dimalab.storymodengine.client.editor.EditorSession.closeEditor()
        Minecraft.getInstance().player?.connection?.sendCommand("sme cutscene id ${current.cutsceneId}")
    }

    fun selectCutscene(name: String) {
        val current = document ?: return
        if (name == current.current) return
        session?.exportState()
        playing = false
        restartEffects()
        current.select(name)
        session?.sync()
    }

    fun addCutscene() {
        val current = document ?: return
        session?.exportState()
        playing = false
        restartEffects()
        current.addCutscene()
        session?.sync()
    }

    fun renameCutscene(from: String, to: String): Boolean {
        val current = document ?: return false
        session?.exportState()
        val renamed = current.renameCutscene(from, to)
        session?.sync()
        return renamed
    }

    fun removeCutscene(name: String) {
        val current = document ?: return
        playing = false
        restartEffects()
        current.removeCutscene(name)
        session?.sync()
    }

    fun captureThumbnail() {
        val current = document ?: return
        val png = CutsceneThumbnails.capture()
        if (png == null) {
            EditorNotifications.error("Нет превью", "Не удалось снять кадр вьюпорта")
            return
        }
        current.setThumbnail(png)
        EditorNotifications.success("Превью обновлено", "Сохраните катсцену, чтобы записать его в файл")
    }

    fun convertToContainer() {
        val current = document ?: return
        if (current.container) return
        session?.exportState()
        val target = CutsceneCatalog.fileId(CutsceneCatalog.cutsceneId(current.entry.id))
        val file = com.dimalab.storymodengine.common.cinematic.format.SmeCutsceneFile(
            current.file.deepCopy(), current.editorState.deepCopy(), LinkedHashMap(current.thumbnails),
        )
        try {
            com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.writeDataBytes(
                target, com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.encode(file),
            )
        } catch (e: Exception) {
            EngineLog.channel("Editor").error("Не удалось записать ${target}", e)
            return
        }
        val source = current.entry.id
        val hadJson = current.inProject
        current.revert()
        close()
        val runtime = com.dimalab.storymodengine.client.runtime.SmeRuntimeClient
        if (hadJson) {
            com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.deleteData(source)
            runtime.notifyChanged(com.dimalab.storymodengine.common.runtime.SmeChange(source, net.minecraft.server.packs.PackType.SERVER_DATA, deleted = true))
        }
        runtime.notifyChanged(
            com.dimalab.storymodengine.common.runtime.SmeChange(
                target, net.minecraft.server.packs.PackType.SERVER_DATA,
                com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.dataFileFor(target),
            ),
        )
        com.dimalab.storymodengine.client.editor.assets.AssetIndex.invalidate()
        EngineLog.channel("Editor").success("Катсцена {} сохранена в .{}", target, com.dimalab.storymodengine.common.cinematic.format.SmeCutscene.EXTENSION)
        open(CutsceneCatalog.entry(target))
    }

    private fun restartEffects() {
        lastPreviewTick = -1
        clearEffects()
    }

    fun focusedDocument(): CutsceneDocument? =
        document?.takeIf { EditorLayout.focused?.active == DockTabs.panel(PANEL) }

    fun undo() {
        val current = document ?: return
        if (current.undo()) session?.sync()
    }

    fun redo() {
        val current = document ?: return
        if (current.redo()) session?.sync()
    }
}

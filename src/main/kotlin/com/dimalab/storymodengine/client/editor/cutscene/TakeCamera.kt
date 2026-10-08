package com.dimalab.storymodengine.client.editor.cutscene

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.client.replay.CameraOperator
import com.dimalab.storymodengine.client.replay.OperatorStyle
import com.dimalab.storymodengine.client.replay.ReplayCutscenes
import com.dimalab.storymodengine.client.replay.TakeLibrary
import net.minecraft.client.Minecraft

object TakeCamera {

    var actor by mutableStateOf(-1)
    var style by mutableStateOf(OperatorStyle.BEHIND)
    var distance by mutableStateOf(4.5f)

    fun apply(session: CutsceneSession, clipId: String) {
        val clip = CutsceneClips.element(session.document.root, clipId) ?: return
        val take = TakeLibrary.parse(CutsceneJson.string(clip, "take", "")) ?: return
        val shotIndex = session.selectedShot
        TakeLibrary.load(take).whenComplete { model, error ->
            Minecraft.getInstance().execute {
                if (error != null || model == null) {
                    EditorNotifications.error("Запись не читается", (error?.cause ?: error)?.message ?: take.toString())
                    return@execute
                }
                val currentClip = CutsceneClips.element(session.document.root, clipId) ?: return@execute
                val shot = session.shotJson(shotIndex) ?: return@execute
                val target = model.actor(actor) ?: CameraOperator.mainActor(model) ?: return@execute
                val camera = CutsceneJson.camera(shot)
                val fov = camera.get("fov")?.takeIf { it.isJsonArray && it.asJsonArray.size() > 0 }?.asJsonArray
                val generated = ReplayCutscenes.operatorCamera(
                    model, target, currentClip, CutsceneJson.origin(session.document.root), style, distance.toDouble(), fov,
                )
                if (generated == null) {
                    EditorNotifications.error("Камера не построена", "Актёр не попадает в диапазон клипа")
                    return@execute
                }
                camera.add("translation", generated.get("translation"))
                camera.add("rotation", generated.get("rotation"))
                if (fov == null) camera.add("fov", generated.get("fov"))
                session.document.edited()
                EditorNotifications.success("Камера поставлена", "Кадр ${shotIndex + 1}: «${style.title}» за ${target.label}")
            }
        }
    }
}

package com.dimalab.storymodengine.client.replay

import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneCatalog
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneDrafts
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneEditing
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneJson
import com.dimalab.storymodengine.client.editor.cutscene.CutsceneSession
import com.dimalab.storymodengine.client.editor.cutscene.TakeClipJson
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.cinematic.anchor.CutsceneOrigin
import com.dimalab.storymodengine.common.cinematic.format.SmeCutscene
import com.dimalab.storymodengine.common.logging.EngineLog
import com.dimalab.storymodengine.common.replay.TakeModel
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.common.replay.TakeActor
import net.minecraft.world.phys.Vec3
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import kotlin.math.cos
import kotlin.math.sin

object ReplayCutscenes {

    var dialogTake by mutableStateOf<ResourceLocation?>(null)
    var dialogStyle by mutableStateOf(OperatorStyle.BEHIND)
    var dialogActor by mutableStateOf(-1)
    var dialogDistance by mutableStateOf(4.5f)

    fun openDialog(take: ResourceLocation) {
        dialogTake = take
        dialogActor = TakeLibrary.summary(take)?.actors?.let { actors ->
            (actors.firstOrNull { it.player } ?: actors.firstOrNull())?.id
        } ?: -1
    }

    fun confirmDialog() {
        val take = dialogTake ?: return
        dialogTake = null
        createFrom(take, dialogStyle, dialogActor, dialogDistance.toDouble())
    }

    fun createFrom(take: ResourceLocation, style: OperatorStyle = OperatorStyle.BEHIND, actorId: Int = -1, distance: Double = 4.5) {
        TakeLibrary.load(take).whenComplete { model, error ->
            Minecraft.getInstance().execute {
                if (error != null || model == null) {
                    EditorNotifications.error("Запись не читается", (error?.cause ?: error)?.message ?: take.toString())
                    return@execute
                }
                create(take, model, style, actorId, distance)
            }
        }
    }

    private fun create(take: ResourceLocation, model: TakeModel, style: OperatorStyle, actorId: Int, distance: Double) {
        val base = take.path.substringAfterLast('/').removeSuffix(".smereplay")
        var id = ResourceLocation(take.namespace, base)
        var suffix = 2
        while (CutsceneCatalog.exists(id)) {
            id = ResourceLocation(take.namespace, "${base}_$suffix")
            suffix++
        }
        val header = model.header
        val seconds = CutsceneSession.round((model.durationTicks / 20f).coerceAtLeast(0.5f), 1000f)
        val origin = CutsceneOrigin(header.originX.toFloat(), header.originY.toFloat(), header.originZ.toFloat(), header.originYaw)
        val root = CutsceneJson.template(origin)
        root.addProperty("duration", seconds)
        val shot = CutsceneJson.shot(0f, seconds)
        val clip = JsonObject()
        clip.addProperty("take", take.toString())
        clip.addProperty("start", 0f)
        clip.addProperty("duration", seconds)
        clip.addProperty("offset", 0f)
        clip.addProperty("placement", "origin")
        clip.add("pivot", TakeClipJson.pivot(header))
        clip.addProperty("blocks", true)
        clip.addProperty("sounds", true)
        clip.addProperty("particles", true)
        clip.addProperty("environment", false)
        clip.addProperty("hideLive", true)
        clip.addProperty("volume", 1f)
        val actor = model.actor(actorId) ?: CameraOperator.mainActor(model)
        if (actor != null) {
            operatorCamera(model, actor, clip, origin, style, distance, null)?.let { shot.add("camera", it) }
        }
        val shots = JsonArray()
        shots.add(shot)
        root.add("shots", shots)
        val takes = JsonArray()
        takes.add(clip)
        root.add("takes", takes)
        val file = CutsceneCatalog.fileId(id)
        CutsceneDrafts.put(file, SmeCutscene.wrap(SmeCutscene.MAIN, root))
        EngineLog.channel("Editor").success("Cutscene {} created from recording {} (not saved)", id, take)
        CutsceneEditing.open(CutsceneCatalog.entry(file))
        AssetIndex.invalidate()
    }

    fun operatorCamera(
        model: TakeModel,
        actor: TakeActor,
        clip: JsonObject,
        origin: CutsceneOrigin,
        style: OperatorStyle,
        distance: Double,
        fov: JsonArray?,
    ): JsonObject? {
        val start = CutsceneJson.number(clip, "start", 0f)
        val duration = CutsceneJson.number(clip, "duration", model.durationTicks / 20f)
        val offset = CutsceneJson.number(clip, "offset", 0f)
        val offsetTick = Math.round(offset * 20f)
        val lastTick = offsetTick + Math.round(duration * 20f) - 1
        val pivot = clip.get("pivot")?.takeIf { it.isJsonObject }?.asJsonObject
        val follow = CutsceneJson.string(clip, "placement", "world") == "origin" && pivot != null
        val px = if (follow) CutsceneJson.number(pivot!!, "x", 0f).toDouble() else 0.0
        val py = if (follow) CutsceneJson.number(pivot!!, "y", 0f).toDouble() else 0.0
        val pz = if (follow) CutsceneJson.number(pivot!!, "z", 0f).toDouble() else 0.0
        val pyaw = if (follow) CutsceneJson.number(pivot!!, "yaw", 0f) else 0f
        val delta = if (follow) origin.yaw() - pyaw else 0f
        val radians = Math.toRadians(delta.toDouble())
        val c = cos(radians)
        val s = sin(radians)
        val toWorld: (Double, Double, Double) -> Vec3 = { x, y, z ->
            if (!follow) Vec3(x, y, z) else {
                val dx = x - px
                val dz = z - pz
                Vec3(origin.x() + dx * c - dz * s, origin.y() + (y - py), origin.z() + dx * s + dz * c)
            }
        }
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level?.takeIf { it.dimension().location().toString() == model.header.dimension }
        val shots = CameraOperator.generate(
            model, actor, offsetTick, lastTick, start, offsetTick, style, distance, 1.4,
            toWorld, delta, level,
        )
        if (shots.isEmpty()) return null
        return CameraOperator.cameraJson(shots, origin, fov)
    }
}

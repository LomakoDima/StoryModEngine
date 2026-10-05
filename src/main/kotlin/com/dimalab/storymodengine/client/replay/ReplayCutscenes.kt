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
import com.dimalab.storymodengine.common.replay.TakeActorKind
import com.dimalab.storymodengine.common.replay.TakeModel
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object ReplayCutscenes {

    fun createFrom(take: ResourceLocation) {
        TakeLibrary.load(take).whenComplete { model, error ->
            Minecraft.getInstance().execute {
                if (error != null || model == null) {
                    EditorNotifications.error("Запись не читается", (error?.cause ?: error)?.message ?: take.toString())
                    return@execute
                }
                create(take, model)
            }
        }
    }

    private fun create(take: ResourceLocation, model: TakeModel) {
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
        startCamera(model, origin)?.let { camera -> shot.add("camera", camera) }
        val shots = JsonArray()
        shots.add(shot)
        root.add("shots", shots)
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
        val takes = JsonArray()
        takes.add(clip)
        root.add("takes", takes)
        val file = CutsceneCatalog.fileId(id)
        CutsceneDrafts.put(file, SmeCutscene.wrap(SmeCutscene.MAIN, root))
        EngineLog.channel("Editor").success("Создана катсцена {} из записи {} (не сохранена)", id, take)
        CutsceneEditing.open(CutsceneCatalog.entry(file))
        AssetIndex.invalidate()
    }

    private fun startCamera(model: TakeModel, origin: CutsceneOrigin): JsonObject? {
        val actor = model.actors.firstOrNull { it.kind == TakeActorKind.PLAYER && it.frames > 0 }
            ?: model.actors.firstOrNull { it.frames > 0 }
            ?: return null
        val tick = actor.spawnTick
        val px = actor.x(tick)
        val py = actor.y(tick)
        val pz = actor.z(tick)
        val yawRadians = Math.toRadians(actor.yaw(tick).toDouble())
        val forwardX = -sin(yawRadians)
        val forwardZ = cos(yawRadians)
        val camX = px - forwardX * 4.5 + forwardZ * 1.2
        val camY = py + 2.2
        val camZ = pz - forwardZ * 4.5 - forwardX * 1.2
        val dx = px - camX
        val dy = py + 1.4 - camY
        val dz = pz - camZ
        val yaw = Math.toDegrees(atan2(-dx, dz)).toFloat()
        val pitch = Math.toDegrees(-atan2(dy, sqrt(dx * dx + dz * dz))).toFloat()
        val originRadians = Math.toRadians(-origin.yaw().toDouble())
        val ox = camX - origin.x()
        val oz = camZ - origin.z()
        val localX = ox * cos(originRadians) - oz * sin(originRadians)
        val localZ = ox * sin(originRadians) + oz * cos(originRadians)
        val camera = JsonObject()
        val translation = JsonObject()
        translation.add("x", key(localX.toFloat()))
        translation.add("y", key((camY - origin.y()).toFloat()))
        translation.add("z", key(localZ.toFloat()))
        camera.add("translation", translation)
        val rotation = JsonObject()
        rotation.add("pitch", key(pitch))
        rotation.add("yaw", key(yaw - origin.yaw()))
        camera.add("rotation", rotation)
        camera.add("fov", key(60f))
        return camera
    }

    private fun key(value: Float): JsonArray {
        val array = JsonArray()
        val key = JsonObject()
        key.addProperty("t", 0f)
        key.addProperty("v", CutsceneSession.round(value, 1000f))
        array.add(key)
        return array
    }
}

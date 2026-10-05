package com.dimalab.storymodengine.client.editor.cutscene

import com.dimalab.storymodengine.client.postfx.PostFxPresets
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.common.cinematic.format.CutsceneDependency
import com.dimalab.storymodengine.common.cinematic.format.SmeCutscene
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.registries.ForgeRegistries

object CutsceneDependencies {

    fun available(kind: String, id: String): Boolean {
        val location = ResourceLocation.tryParse(id)
        return when (kind) {
            CutsceneDependency.SOUND -> location != null && ForgeRegistries.SOUND_EVENTS.containsKey(location)
            CutsceneDependency.VFX -> location != null && location in VfxRegistry.ids()
            CutsceneDependency.POSTFX -> PostFxPresets.of(id) != null
            CutsceneDependency.VIDEO -> location != null && net.minecraft.client.Minecraft.getInstance().resourceManager.getResource(location).isPresent
            CutsceneDependency.TAKE -> com.dimalab.storymodengine.client.replay.TakeLibrary.parse(id)
                ?.let { net.minecraft.client.Minecraft.getInstance().resourceManager.getResource(it).isPresent } == true
            else -> true
        }
    }

    fun missing(file: JsonObject): List<CutsceneDependency> =
        SmeCutscene.dependencies(file).filter { !available(it.kind, it.id) }

    fun describe(dependency: CutsceneDependency): String = when (dependency.kind) {
        CutsceneDependency.SOUND -> "звук ${dependency.id}"
        CutsceneDependency.VFX -> "VFX ${dependency.id}"
        CutsceneDependency.POSTFX -> "эффект экрана ${dependency.id}"
        CutsceneDependency.VIDEO -> "видео ${dependency.id}"
        CutsceneDependency.TAKE -> "запись ${dependency.id}"
        else -> dependency.id
    } + " («${dependency.cutscene}»)"

    fun clipBroken(kind: ClipKind, json: JsonObject): Boolean {
        fun text(key: String): String? = json.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
        return when (kind) {
            ClipKind.SOUNDS -> text("sound")?.let { !available(CutsceneDependency.SOUND, it) } ?: true
            ClipKind.VFX -> {
                val action = text("action")?.lowercase() ?: "play"
                action == "play" && (text("effect")?.let { !available(CutsceneDependency.VFX, it) } ?: true)
            }
            ClipKind.POSTFX -> text("preset")?.let { !available(CutsceneDependency.POSTFX, it) } ?: true
            ClipKind.VIDEOS -> text("video")?.let { !available(CutsceneDependency.VIDEO, it) } ?: true
            ClipKind.TAKES -> text("take")?.let { !available(CutsceneDependency.TAKE, it) } ?: true
            else -> false
        }
    }
}

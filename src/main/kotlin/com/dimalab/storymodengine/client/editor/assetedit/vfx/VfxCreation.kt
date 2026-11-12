package com.dimalab.storymodengine.client.editor.assetedit.vfx

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.editor.assets.AssetSource
import com.dimalab.storymodengine.client.vfx.compile.VfxRegistry
import com.dimalab.storymodengine.client.vfx.definition.VfxJson
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import net.minecraft.resources.ResourceLocation
import java.util.Locale

object VfxCreation {

    var dialogOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var template by mutableStateOf("fire")

    fun open() {
        name = ""
        template = "fire"
        dialogOpen = true
    }

    fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it.isLetterOrDigit() || it == '_' || it == '/') it else '_' }.joinToString("")
        return cleaned.trim('_', '/').ifEmpty { "effect" }
    }

    fun fileId(effectName: String): ResourceLocation = ResourceLocation(StoryModEngine.MODID, "sme_vfx/$effectName.${com.dimalab.storymodengine.client.vfx.format.SmeVfx.EXTENSION}")

    fun create() {
        val effectName = sanitize(name)
        val id = fileId(effectName)
        val source = VfxTemplates.byId(template) ?: VfxTemplates.all.first()
        val json = source.build()
        try {
            ProjectPack.write(id, com.dimalab.storymodengine.client.vfx.format.SmeVfx.encode(json))
            val effectId = ResourceLocation(StoryModEngine.MODID, effectName)
            VfxRegistry.register(VfxJson.parse(effectId, json.deepCopy()))
            EngineLog.channel("Editor").success("Создан VFX-эффект {}", effectId)
        } catch (e: Exception) {
            EngineLog.channel("Editor").error("Не удалось создать VFX-эффект", e)
            return
        }
        dialogOpen = false
        AssetIndex.invalidate()
        AssetIndex.ensureBuilt()
        EditorDocuments.openEditor(
            AssetEntry(id, AssetKind.VFX, AssetSource.SME, ProjectPack.NAME, effectName, "vfx/${StoryModEngine.MODID}"),
        )
    }
}

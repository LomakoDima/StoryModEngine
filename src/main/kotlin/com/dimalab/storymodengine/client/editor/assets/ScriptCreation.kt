package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.docs.ScriptDocument
import com.dimalab.storymodengine.client.editor.ui.EditorNotifications
import com.dimalab.storymodengine.common.scripting.SmeScripts
import net.minecraft.resources.ResourceLocation
import java.util.Locale

object ScriptCreation {

    var dialogOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var namespace by mutableStateOf("")

    fun open() {
        name = ""
        namespace = com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace
        dialogOpen = true
    }

    fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).map { if (it in 'a'..'z' || it in '0'..'9' || it == '_') it else '_' }.joinToString("")
        return cleaned.trim('_').ifEmpty { "new_story" }
    }

    fun sanitizeNamespace(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' || it == '-' }
        return cleaned.ifEmpty { com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace }
    }

    fun fileId(storyName: String, space: String): ResourceLocation =
        ResourceLocation(space, "${SmeScripts.DIRECTORY}/$storyName${SmeScripts.EXTENSION}")

    fun create() {
        val storyName = sanitize(name)
        val space = sanitizeNamespace(namespace)
        val id = fileId(storyName, space)
        val existsOnServer = net.minecraft.client.Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(id)?.isPresent == true
        if (ProjectPack.containsData(id) || existsOnServer) {
            EditorNotifications.error("Не создано", "Сценарий $id уже есть")
            return
        }
        ScriptDocument.putDraft(id, template(storyName))
        dialogOpen = false
        EditorDocuments.openEditor(AssetIndex.scriptEntry(id, null, AssetSource.RESOURCE_PACK, ProjectPack.ID))
    }

    fun template(story: String): String = """
        |story $story {
        |
        |    var ${story}.visits = 0
        |
        |    trigger ${story}_start {
        |        when time 20
        |        once
        |        run {
        |            set ${story}.visits += 1
        |            start dialogue ${story}_hello
        |        }
        |    }
        |
        |    dialogue ${story}_hello {
        |        Narrator: "Hello! This is the story «$story»."
        |        end
        |    }
        |}
        |""".trimMargin()
}

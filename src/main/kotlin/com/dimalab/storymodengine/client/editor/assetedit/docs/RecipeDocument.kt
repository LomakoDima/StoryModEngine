package com.dimalab.storymodengine.client.editor.assetedit.docs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocument
import com.dimalab.storymodengine.client.editor.assetedit.AssetProperty
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeAdvancement
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredient
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeProblem
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeSpec
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeStation
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeType
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeValidation
import com.dimalab.storymodengine.client.editor.assets.AssetEntry
import com.google.gson.JsonObject

class RecipeDocument(entry: AssetEntry) : AssetDocument(entry), com.dimalab.storymodengine.common.runtime.SmeLiveOwner {

    var root: JsonObject = JsonObject()
        private set

    var problems by mutableStateOf<List<RecipeProblem>>(emptyList())
        private set

    var slots: MutableList<RecipeIngredient> = MutableList(9) { RecipeIngredient.EMPTY }
        private set

    var selectedSlot by mutableStateOf(-1)

    var selectedKey by mutableStateOf("")

    private var committed: JsonObject = JsonObject()

    var inRecipeBook by mutableStateOf(true)

    val spec: RecipeSpec get() = RecipeSpec(root)

    val history = com.dimalab.storymodengine.client.editor.assetedit.DocumentHistory()

    fun undo() {
        val previous = history.undo(root) ?: return
        root = previous
        committed = root.deepCopy()
        slots = spec.readGrid()
        changed()
        revalidate()
        publishLive()
    }

    fun redo() {
        val next = history.redo(root) ?: return
        root = next
        committed = root.deepCopy()
        slots = spec.readGrid()
        changed()
        revalidate()
        publishLive()
    }

    var fromProject = true
        private set

    override val editable: Boolean get() = fromProject

    override val packType: net.minecraft.server.packs.PackType get() = net.minecraft.server.packs.PackType.SERVER_DATA

    fun recipeId(): net.minecraft.resources.ResourceLocation =
        if (entry.id.path.startsWith("recipes/")) {
            net.minecraft.resources.ResourceLocation(entry.id.namespace, entry.id.path.removePrefix("recipes/").removeSuffix(".json"))
        } else {
            entry.id
        }

    override val saveHint: String
        get() = "Рецепт запишется в data/${entry.id.namespace}/${entry.id.path} пакета «${ProjectPack.NAME}»"

    override fun blockSave(): String? {
        val fatal = problems.filter { it.level == com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeProblemLevel.ERROR }
        if (fatal.isEmpty()) return null
        return fatal.first().message + if (fatal.size > 1) " (и ещё ${fatal.size - 1})" else ""
    }

    override fun properties(): List<AssetProperty> = emptyList()

    override fun info(): List<Pair<String, String>> {
        val current = spec
        return listOf(
            "ID" to entry.id.toString(),
            "Тип" to (RecipeType.of(current.rawType)?.title ?: current.rawType),
            "Результат" to current.resultItem.ifBlank { "—" },
            "Проблем" to problems.size.toString(),
            "В книге рецептов" to if (inRecipeBook) "да" else "нет",
        )
    }

    var draft = false
        private set

    override val startsDirty: Boolean get() = draft

    override fun read() {
        val pending = com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeDrafts.get(entry.id)
        draft = pending != null && !ProjectPack.containsData(entry.id)
        fromProject = draft || ProjectPack.containsData(entry.id)
        root = when {
            draft -> pending!!
            fromProject -> ProjectPack.readData(entry.id) ?: RecipeSpec.template(RecipeType.CRAFTING_SHAPED)
            else -> com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCatalog.sourceOf(recipeId())
                ?: RecipeSpec.template(RecipeType.CRAFTING_SHAPED)
        }
        slots = spec.readGrid()
        committed = root.deepCopy()
        history.reset()
        selectedSlot = -1
        inRecipeBook = draft || ProjectPack.containsData(RecipeAdvancement.fileId(entry.id)) || !ProjectPack.containsData(entry.id)
        revalidate()
    }

    override fun write() {
        ProjectPack.writeData(entry.id, root)
        if (draft) {
            draft = false
            com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeDrafts.remove(entry.id)
            com.dimalab.storymodengine.client.editor.assets.AssetIndex.invalidate()
        }
        val advancement = RecipeAdvancement.fileId(entry.id)
        if (inRecipeBook) ProjectPack.writeData(advancement, RecipeAdvancement.build(entry.id, spec)) else ProjectPack.deleteData(advancement)
    }

    fun replaceRoot(next: JsonObject) {
        root = next
        slots = spec.readGrid()
        edited()
    }

    fun edited(merge: String? = null) {
        history.record(committed, merge)
        committed = root.deepCopy()
        changed()
        revalidate()
        publishLive()
    }

    private fun publishLive() {
        if (com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeValidation.fatal(problems)) {
            return
        }
        com.dimalab.storymodengine.common.runtime.SmeLiveSession.claim(entry.id, this)
        com.dimalab.storymodengine.common.runtime.SmeRuntime.notify(
            com.dimalab.storymodengine.common.runtime.SmeChange(
                entry.id,
                net.minecraft.server.packs.PackType.SERVER_DATA,
                payload = root.deepCopy(),
                live = true,
            ),
        )
    }

        override val liveTitle: String get() = title

    override fun pullFromDisk() {
        load()
    }

override fun restoreFromDisk() {
        val onDisk = ProjectPack.readData(entry.id)
        com.dimalab.storymodengine.common.runtime.SmeRuntime.notify(
            com.dimalab.storymodengine.common.runtime.SmeChange(
                entry.id,
                net.minecraft.server.packs.PackType.SERVER_DATA,
                payload = onDisk,
                deleted = onDisk == null,
            ),
        )
    }

    fun setType(type: RecipeType) {
        val current = spec
        if (RecipeType.of(current.rawType) == type) return
        current.applyType(type)
        if (type.station == RecipeStation.GRID) current.writeGrid(slots) else slots = MutableList(9) { RecipeIngredient.EMPTY }
        selectedSlot = -1
        edited()
    }

    fun setSlot(index: Int, ingredient: RecipeIngredient) {
        if (index !in 0 until 9) return
        slots[index] = ingredient
        spec.writeGrid(slots)
        edited()
    }

    fun slot(index: Int): RecipeIngredient = slots.getOrElse(index) { RecipeIngredient.EMPTY }

    private fun revalidate() {
        problems = RecipeValidation.check(spec)
    }
}

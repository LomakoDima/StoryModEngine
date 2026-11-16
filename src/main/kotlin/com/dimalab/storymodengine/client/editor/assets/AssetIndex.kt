package com.dimalab.storymodengine.client.editor.assets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.viewport.ModelPreviews
import com.dimalab.storymodengine.common.StoryModEngine
import com.dimalab.storymodengine.common.logging.EngineLog
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.fml.loading.FMLPaths
import net.minecraftforge.registries.ForgeRegistries
import java.nio.file.Files
import java.util.TreeMap
import java.util.concurrent.CompletableFuture

enum class AssetKind(val title: String, val icon: String) {
    TEXTURE("Текстура", "texture"),
    SOUND_EVENT("Звуковое событие", "sound_event"),
    SOUND_FILE("Звук", "sound"),
    MODEL("Модель", "model"),
    PREFAB("Префаб", "objects"),
    VFX("VFX-эффект", "star_filled"),
    STRUCTURE("Постройка", "home"),
    FEATURE("Ландшафт", "objects"),
    WORLD_STRUCTURE("Структура мира", "zone"),
    ITEM("Предмет", "item"),
    BLOCK("Блок", "block"),
    FONT("Шрифт", "font"),
    SHADER("Шейдер", "shader"),
    LANG("Локализация", "lang"),
    RECIPE("Рецепт", "grid"),
    CUTSCENE("Катсцена", "cutscene"),
    VIDEO("Видео", "video"),
    REPLAY("Запись", "replay"),
    SCRIPT("Сценарий", "script"),
    CUSTOM_ITEM("Предмет проекта", "item"),
    CREATIVE_TABS("Вкладки креатива", "grid_view"),
    NPC_TEMPLATE("NPC проекта", "npc"),
    NPC_INSTANCE("NPC в мире", "npc"),
    OTHER("Файл", "file"),
}

enum class AssetSource(val title: String) {
    MINECRAFT("Minecraft"),
    MODS("Моды"),
    RESOURCE_PACK("Ресурспаки"),
    SME("SME"),
}

class AssetEntry(
    val id: ResourceLocation,
    val kind: AssetKind,
    val source: AssetSource,
    val packId: String,
    val name: String,
    val folderKey: String,
    val frames: List<ResourceLocation> = emptyList(),
) {
    val key: String = if (frames.size > 1) "SEQ|$id" else "${kind.name}|$id"
    val sequence: Boolean get() = frames.size > 1
}

class AssetFolder(val key: String, val name: String, val icon: String) {
    val folders = TreeMap<String, AssetFolder>()
    val assets = ArrayList<AssetEntry>()
    var total = 0

    fun child(name: String, icon: String = "folder"): AssetFolder =
        folders.getOrPut(name) { AssetFolder("$key/$name", name, icon) }

    fun childList(): List<AssetFolder> = folders.values.toList()
}

class AssetSnapshot(val roots: List<AssetFolder>, val folders: Map<String, AssetFolder>, val all: List<AssetEntry>)

object AssetIndex {

    const val FAVORITES_KEY = "★"
    const val ALL_KEY = "all"
    const val SCRIPTS_KEY = "scripts"
    const val ITEMS_KEY = "project_items"
    const val NPCS_KEY = "project_npcs"
    const val CREATIVE_KEY = "creative_tabs"

    var snapshot by mutableStateOf<AssetSnapshot?>(null)
        private set
    var building by mutableStateOf(false)
        private set

    val favorites = mutableStateListOf<String>()
    private var favoritesLoaded = false

    val projectFolders = mutableStateListOf<String>()
    private var projectFoldersLoaded = false

    private var generation = 0

    private val favoritesFile get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_favorites.json")

    private val projectFoldersFile get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_folders.json")

    fun ensureBuilt() {
        loadFavorites()
        loadProjectFolders()
        if (snapshot != null || building) return
        rebuild()
    }

    fun namespacePath(folderKey: String): String? =
        if (folderKey.startsWith("ns:")) folderKey.removePrefix("ns:") else null

    fun rememberProjectFolder(path: String) {
        if (path in projectFolders) return
        projectFolders.add(path)
        saveProjectFolders()
    }

    @JvmStatic
    fun invalidate() {
        generation++
        snapshot = null
        building = false
        ModelPreviews.invalidate()
        AssetPreviews.invalidate()
        WorldContent.invalidate()
        com.dimalab.storymodengine.client.editor.assetedit.audio.OggWaveform.invalidate()
        com.dimalab.storymodengine.client.editor.prefab.Prefabs.invalidate()
        com.dimalab.storymodengine.client.editor.cutscene.CutsceneThumbnails.invalidateAll()
        com.dimalab.storymodengine.client.video.VideoThumbnails.invalidate()
        com.dimalab.storymodengine.client.replay.TakeLibrary.invalidateAll()
    }

    fun rebuild() {
        loadProjectFolders()
        val minecraft = Minecraft.getInstance()
        val token = ++generation
        building = true
        val soundIds = minecraft.soundManager.availableSounds.toList()
        val world = WorldContent.collect()
        val folderPaths = projectFolders.toList()
        val grouped = com.dimalab.storymodengine.client.editor.settings.EditorSettings.groupSequences
        CompletableFuture.supplyAsync({ build(soundIds, folderPaths, grouped, world).also { InvalidAssetNames.checkProject() } }, com.dimalab.storymodengine.client.EditorBackground.EXECUTOR).whenComplete { result, error ->
            minecraft.execute {
                if (token != generation) return@execute
                building = false
                if (error != null) {
                    EngineLog.channel("Editor").error("Could not build the asset index", error)
                    snapshot = AssetSnapshot(emptyList(), emptyMap(), emptyList())
                } else {
                    snapshot = result
                    EngineLog.channel("Editor").info("Asset index: {} files", result.all.size)
                }
            }
        }
    }

    private fun sourceOf(namespace: String, packId: String): AssetSource = when {
        packId.startsWith("file/") -> AssetSource.RESOURCE_PACK
        namespace == "minecraft" || namespace == "realms" -> AssetSource.MINECRAFT
        namespace == StoryModEngine.MODID -> AssetSource.SME
        else -> AssetSource.MODS
    }

    private fun kindOf(path: String): AssetKind? = when {
        path.endsWith(".png.mcmeta") -> null
        path.endsWith(".png") && path.startsWith("textures/") -> AssetKind.TEXTURE
        path.endsWith(".ogg") -> AssetKind.SOUND_FILE
        com.dimalab.storymodengine.client.video.VideoSource.isVideoPath(path) -> AssetKind.VIDEO
        path.startsWith("replays/") && path.endsWith(".smereplay") -> AssetKind.REPLAY
        path.endsWith(".gltf") || path.endsWith(".glb") -> AssetKind.MODEL
        path.startsWith("sme_prefabs/") && path.endsWith(".json") -> AssetKind.PREFAB
        path.startsWith("sme_vfx/") && (path.endsWith(".json") || path.endsWith(".smevfx")) -> AssetKind.VFX
        path.startsWith("font/") && (path.endsWith(".json") || path.endsWith(".ttf") || path.endsWith(".otf")) -> AssetKind.FONT
        path.startsWith("fonts/") -> AssetKind.FONT
        path.startsWith("shaders/") -> AssetKind.SHADER
        path.startsWith("lang/") -> AssetKind.LANG
        path.endsWith(".png") -> AssetKind.TEXTURE
        else -> AssetKind.OTHER
    }

    private fun build(soundIds: List<ResourceLocation>, folderPaths: List<String>, grouped: Boolean, world: WorldContentSnapshot): AssetSnapshot {
        val manager = Minecraft.getInstance().resourceManager
        val folders = HashMap<String, AssetFolder>()
        val all = ArrayList<AssetEntry>()

        val favoritesRoot = AssetFolder(FAVORITES_KEY, "Избранное", "star_filled")
        val modelsRoot = AssetFolder("models", "Модели SME", "model")
        val prefabsRoot = AssetFolder("prefabs", "Префабы", "objects")
        val vfxRoot = AssetFolder("vfx", "VFX", "star_filled")
        val soundsRoot = AssetFolder("sound_events", "Звуковые события", "sound_event")
        val structuresRoot = AssetFolder("structures", "Постройки", "home")
        val featuresRoot = AssetFolder("features", "Ландшафт", "objects")
        val worldRoot = AssetFolder("world_structures", "Структуры мира", "zone")
        val cutscenesRoot = AssetFolder("cutscenes", "Катсцены", "cutscene")
        val videosRoot = AssetFolder("videos", "Видео", "video")
        val replaysRoot = AssetFolder("replays", "Записи", "replay")
        val recipesRoot = AssetFolder("recipes", "Рецепты", "grid")
        val scriptsRoot = AssetFolder(SCRIPTS_KEY, "Сценарии", "script")
        val projectItemsRoot = AssetFolder(ITEMS_KEY, "Предметы проекта", "item")
        val creativeRoot = AssetFolder(CREATIVE_KEY, "Вкладки креатива", "grid_view")
        val npcsRoot = AssetFolder(NPCS_KEY, "NPC проекта", "npc")
        val loadedRecipesRoot = AssetFolder("recipes_loaded", "Рецепты (загруженные)", "grid")
        val itemsRoot = AssetFolder("items", "Предметы", "item")
        val blocksRoot = AssetFolder("blocks", "Блоки", "block")
        val filesRoot = TreeMap<String, AssetFolder>()

        fun register(folder: AssetFolder) {
            folders[folder.key] = folder
            folder.folders.values.forEach { register(it) }
        }

        val files = TreeMap<ResourceLocation, net.minecraft.server.packs.resources.Resource>()
        for (directory in DIRECTORIES) {
            try {
                files.putAll(manager.listResources(directory) { location -> location.path.contains('.') })
            } catch (e: Exception) {
                EngineLog.channel("Editor").warn("Could not read {}: {}", directory, e.toString())
            }
        }
        for ((location, resource) in files) {
            val kind = kindOf(location.path) ?: continue
            val packId = try { resource.sourcePackId() } catch (e: Exception) { "?" }
            val root = filesRoot.getOrPut(location.namespace) { AssetFolder("ns:${location.namespace}", location.namespace, "content") }
            val segments = location.path.split('/')
            var folder = root
            for (segment in segments.dropLast(1)) {
                folder = folder.child(segment)
            }
            val entry = AssetEntry(location, kind, sourceOf(location.namespace, packId), packId, segments.last(), folder.key)
            folder.assets += entry
            all += entry
            if (kind == AssetKind.MODEL) {
                ModelPreviews.modelName(location)?.let { name ->
                    val model = AssetEntry(location, AssetKind.MODEL, sourceOf(location.namespace, packId), packId, name, modelsRoot.key)
                    modelsRoot.assets += model
                }
            }
            if (kind == AssetKind.VFX) {
                vfxRoot.child(location.namespace, "folder").assets += AssetEntry(location, AssetKind.VFX, sourceOf(location.namespace, packId), packId,
                    location.path.removePrefix("sme_vfx/").removeSuffix(".json").removeSuffix(".smevfx"), vfxRoot.child(location.namespace, "folder").key)
            }
            if (kind == AssetKind.REPLAY) {
                val folder = replaysRoot.child(location.namespace, "folder")
                folder.assets += AssetEntry(location, AssetKind.REPLAY, sourceOf(location.namespace, packId), packId,
                    segments.last().removeSuffix(".smereplay"), folder.key)
            }
            if (kind == AssetKind.VIDEO) {
                val folder = videosRoot.child(location.namespace, "folder")
                folder.assets += AssetEntry(location, AssetKind.VIDEO, sourceOf(location.namespace, packId), packId, segments.last(), folder.key)
            }
            if (kind == AssetKind.PREFAB) {
                prefabsRoot.assets += AssetEntry(location, AssetKind.PREFAB, sourceOf(location.namespace, packId), packId, segments.last().removeSuffix(".json"), prefabsRoot.key)
            }
        }

        fillWorldRoot(structuresRoot, world.templates, AssetKind.STRUCTURE, all)
        fillWorldRoot(featuresRoot, world.features, AssetKind.FEATURE, all)
        fillWorldRoot(worldRoot, world.structures, AssetKind.WORLD_STRUCTURE, all)

        for (id in soundIds.sorted()) {
            val folder = soundsRoot.child(id.namespace, "folder")
            val entry = AssetEntry(id, AssetKind.SOUND_EVENT, sourceOf(id.namespace, ""), "", id.path, folder.key)
            folder.assets += entry
            all += entry
        }

        for ((key, item) in ForgeRegistries.ITEMS.entries.sortedBy { it.key.location() }) {
            val id = key.location()
            val isBlock = item is net.minecraft.world.item.BlockItem
            val root = if (isBlock) blocksRoot else itemsRoot
            val folder = root.child(id.namespace, "folder")
            val entry = AssetEntry(id, if (isBlock) AssetKind.BLOCK else AssetKind.ITEM, sourceOf(id.namespace, ""), "", id.path, folder.key)
            folder.assets += entry
            all += entry
        }

        for (id in com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.listData("recipes")) {
            val folder = recipesRoot.child(id.namespace, "folder")
            val name = id.path.substringAfterLast('/')
            val entry = AssetEntry(id, AssetKind.RECIPE, AssetSource.RESOURCE_PACK, com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ID, name, folder.key)
            folder.assets += entry
            all += entry
        }

        val scripts = java.util.TreeMap<ResourceLocation, String>(world.scripts)
        for (id in com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.listData(
            com.dimalab.storymodengine.common.scripting.SmeScripts.DIRECTORY, listOf(com.dimalab.storymodengine.common.scripting.SmeScripts.EXTENSION),
        )) {
            scripts[id] = com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ID
        }
        for ((id, packId) in scripts) {
            all += scriptEntry(id, scriptsRoot, if (packId == com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ID) AssetSource.RESOURCE_PACK else sourceOf(id.namespace, packId), packId)
        }

        val itemFiles = java.util.TreeMap<ResourceLocation, String>()
        for (definition in com.dimalab.storymodengine.common.item.ItemDefinitions.all()) {
            itemFiles[com.dimalab.storymodengine.common.item.ItemDefinitions.fileId(definition.id())] = definition.name()
        }
        for (file in com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.listData(com.dimalab.storymodengine.common.item.ItemDefinitions.FOLDER)) {
            if (file !in itemFiles) {
                val itemId = com.dimalab.storymodengine.common.item.ItemDefinitions.itemIdOfFile(file) ?: continue
                itemFiles[file] = itemId.path
            }
        }
        for ((file, name) in itemFiles) {
            all += itemEntry(file, name, projectItemsRoot)
        }

        val npcFiles = java.util.TreeMap<ResourceLocation, String>(compareBy { it.toString() })
        for (template in com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.all()) {
            npcFiles[com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.fileId(template.id())] = template.appearance().displayName().ifBlank { template.id().path }
        }
        for (file in com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.listData(com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.FOLDER)) {
            if (file !in npcFiles) {
                val templateId = com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.idOfFile(file) ?: continue
                npcFiles[file] = templateId.path
            }
        }
        for ((file, name) in npcFiles) {
            all += npcEntry(file, name, npcsRoot)
        }

        val creative = com.dimalab.storymodengine.client.editor.assetedit.docs.CreativeTabsDocument.entry(
            com.dimalab.storymodengine.client.editor.settings.EditorSettings.projectNamespace,
        )
        val creativeEntry = AssetEntry(creative.id, creative.kind, creative.source, creative.packId, creative.name, creativeRoot.key)
        creativeRoot.assets += creativeEntry
        all += creativeEntry

        for (entry in com.dimalab.storymodengine.client.editor.cutscene.CutsceneCatalog.entries(cutscenesRoot)) {
            all += entry
        }

        for (id in world.recipeIds) {
            val folder = loadedRecipesRoot.child(id.namespace, "folder")
            val entry = AssetEntry(id, AssetKind.RECIPE, sourceOf(id.namespace, ""), "", id.path.substringAfterLast('/'), folder.key)
            folder.assets += entry
            all += entry
        }

        applyProjectFolders(filesRoot, folderPaths)
        if (grouped) filesRoot.values.forEach { collapseSequences(it) }
        val allRoot = AssetFolder(ALL_KEY, "Все", "content")
        for (root in listOf(modelsRoot, prefabsRoot, vfxRoot, projectItemsRoot, npcsRoot, creativeRoot, scriptsRoot, cutscenesRoot, videosRoot, replaysRoot, recipesRoot, loadedRecipesRoot, structuresRoot, featuresRoot, worldRoot, soundsRoot, itemsRoot, blocksRoot) + filesRoot.values) {
            allRoot.folders[root.name] = root
        }
        val roots = listOf(favoritesRoot, allRoot)
        roots.forEach { register(it) }
        roots.forEach { countTotals(it) }
        return AssetSnapshot(roots, folders, all)
    }

    fun itemEntry(file: ResourceLocation, name: String, root: AssetFolder?): AssetEntry {
        val itemId = com.dimalab.storymodengine.common.item.ItemDefinitions.itemIdOfFile(file) ?: file
        val folder = root?.child(itemId.namespace, "folder")
        val entry = AssetEntry(file, AssetKind.CUSTOM_ITEM, AssetSource.RESOURCE_PACK, com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ID,
            name, folder?.key ?: "$ITEMS_KEY/${itemId.namespace}")
        folder?.assets?.add(entry)
        return entry
    }

    fun npcEntry(file: ResourceLocation, name: String, root: AssetFolder?): AssetEntry {
        val templateId = com.dimalab.storymodengine.common.entity.npc.template.NpcTemplates.idOfFile(file) ?: file
        val folder = root?.child(templateId.namespace, "folder")
        val entry = AssetEntry(file, AssetKind.NPC_TEMPLATE, AssetSource.RESOURCE_PACK, com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.ID,
            name, folder?.key ?: "$NPCS_KEY/${templateId.namespace}")
        folder?.assets?.add(entry)
        return entry
    }

    fun scriptEntry(id: ResourceLocation, root: AssetFolder?, source: AssetSource, packId: String): AssetEntry {
        val relative = id.path.removePrefix(com.dimalab.storymodengine.common.scripting.SmeScripts.DIRECTORY + "/")
        val segments = relative.split('/')
        var folderKey = "$SCRIPTS_KEY/${id.namespace}"
        var folder = root?.child(id.namespace, "folder")
        for (segment in segments.dropLast(1)) {
            folder = folder?.child(segment)
            folderKey += "/$segment"
        }
        val entry = AssetEntry(id, AssetKind.SCRIPT, source, packId, segments.last().removeSuffix(com.dimalab.storymodengine.common.scripting.SmeScripts.EXTENSION), folder?.key ?: folderKey)
        folder?.assets?.add(entry)
        return entry
    }

    private fun applyProjectFolders(filesRoot: TreeMap<String, AssetFolder>, folderPaths: List<String>) {
        for (key in folderPaths.sorted()) {
            val parts = key.split('/')
            if (parts.size < 2) continue
            val namespace = parts[0]
            val root = filesRoot.getOrPut(namespace) { AssetFolder("ns:$namespace", namespace, "content") }
            var folder = root
            for (segment in parts.drop(1)) folder = folder.child(segment)
        }
    }

    private val SEQUENCE = Regex("^(.+?)_(\\d{1,4})\\.png$")

    private fun collapseSequences(folder: AssetFolder) {
        folder.folders.values.forEach { collapseSequences(it) }
        val groups = LinkedHashMap<String, MutableList<AssetEntry>>()
        for (entry in folder.assets) {
            if (entry.kind != AssetKind.TEXTURE) continue
            val match = SEQUENCE.find(entry.name) ?: continue
            groups.getOrPut(match.groupValues[1]) { ArrayList() } += entry
        }
        val collapsed = ArrayList<AssetEntry>()
        val removed = HashSet<String>()
        for ((base, list) in groups) {
            if (list.size < 3) continue
            val sorted = list.sortedBy { SEQUENCE.find(it.name)!!.groupValues[2].toInt() }
            val first = sorted.first()
            collapsed += AssetEntry(first.id, first.kind, first.source, first.packId, base + ".png", folder.key, sorted.map { it.id })
            sorted.forEach { removed += it.key }
        }
        if (collapsed.isEmpty()) return
        val kept = folder.assets.filterTo(ArrayList()) { it.key !in removed }
        kept += collapsed
        kept.sortBy { it.name }
        folder.assets.clear()
        folder.assets.addAll(kept)
    }

    private fun fillWorldRoot(root: AssetFolder, ids: List<ResourceLocation>, kind: AssetKind, all: ArrayList<AssetEntry>) {
        for (id in ids) {
            var folder = root.child(id.namespace, "folder")
            val segments = id.path.split('/')
            for (segment in segments.dropLast(1)) folder = folder.child(segment)
            val entry = AssetEntry(id, kind, sourceOf(id.namespace, ""), "", segments.last(), folder.key)
            folder.assets += entry
            all += entry
        }
    }

    private fun countTotals(folder: AssetFolder): Int {
        folder.total = folder.assets.size + folder.folders.values.sumOf { countTotals(it) }
        return folder.total
    }

    fun vfxEffectId(entry: AssetEntry): ResourceLocation? =
        if (entry.kind == AssetKind.VFX) {
            ResourceLocation.tryParse("${entry.id.namespace}:${entry.id.path.removePrefix("sme_vfx/").removeSuffix(".json").removeSuffix(".smevfx")}")
        } else {
            null
        }

    fun isFavorite(entry: AssetEntry): Boolean = entry.key in favorites

    fun toggleFavorite(entry: AssetEntry) {
        if (!favorites.remove(entry.key)) favorites.add(entry.key)
        saveFavorites()
    }

    fun favoriteEntries(snapshot: AssetSnapshot): List<AssetEntry> {
        val keys = favorites.toSet()
        return snapshot.all.filter { it.key in keys }.distinctBy { it.key }
    }

    private fun loadFavorites() {
        if (favoritesLoaded) return
        favoritesLoaded = true
        try {
            val file = favoritesFile
            if (!Files.exists(file)) return
            val array = JsonParser.parseString(Files.readString(file)).asJsonArray
            favorites.clear()
            array.forEach { favorites.add(it.asString) }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not read favorites: {}", e.toString())
        }
    }

    private fun saveFavorites() {
        try {
            val file = favoritesFile
            Files.createDirectories(file.parent)
            val array = JsonArray()
            favorites.forEach { array.add(it) }
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(array))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not save favorites: {}", e.toString())
        }
    }

    private fun loadProjectFolders() {
        if (projectFoldersLoaded) return
        projectFoldersLoaded = true
        try {
            val file = projectFoldersFile
            if (!Files.exists(file)) return
            val array = JsonParser.parseString(Files.readString(file)).asJsonArray
            projectFolders.clear()
            array.forEach { projectFolders.add(it.asString) }
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not read project folders: {}", e.toString())
        }
    }

    private fun saveProjectFolders() {
        try {
            val file = projectFoldersFile
            Files.createDirectories(file.parent)
            val array = JsonArray()
            projectFolders.forEach { array.add(it) }
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(array))
        } catch (e: Exception) {
            EngineLog.channel("Editor").warn("Could not save project folders: {}", e.toString())
        }
    }

    private val DIRECTORIES = listOf("textures", "sounds", "storymodengine", "font", "fonts", "shaders", "lang", "models", "blockstates", "particles", "texts", "sme_prefabs", "sme_vfx", "videos", "replays")
}

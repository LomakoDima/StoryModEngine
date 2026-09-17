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
    ITEM("Предмет", "item"),
    BLOCK("Блок", "block"),
    FONT("Шрифт", "font"),
    SHADER("Шейдер", "shader"),
    LANG("Локализация", "lang"),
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
    val animated: Boolean = false,
) {
    val key: String = "${kind.name}|$id"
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

    var snapshot by mutableStateOf<AssetSnapshot?>(null)
        private set
    var building by mutableStateOf(false)
        private set

    val favorites = mutableStateListOf<String>()
    private var favoritesLoaded = false

    private var generation = 0

    private val favoritesFile get() = FMLPaths.CONFIGDIR.get().resolve("storymodengine").resolve("editor_favorites.json")

    fun ensureBuilt() {
        loadFavorites()
        if (snapshot != null || building) return
        rebuild()
    }

    @JvmStatic
    fun invalidate() {
        generation++
        snapshot = null
        building = false
        ModelPreviews.invalidate()
        AssetPreviews.invalidate()
    }

    fun rebuild() {
        val minecraft = Minecraft.getInstance()
        val token = ++generation
        building = true
        val soundIds = minecraft.soundManager.availableSounds.toList()
        CompletableFuture.supplyAsync { build(soundIds) }.whenComplete { result, error ->
            minecraft.execute {
                if (token != generation) return@execute
                building = false
                if (error != null) {
                    EngineLog.channel("Editor").error("Не удалось построить индекс ассетов", error)
                    snapshot = AssetSnapshot(emptyList(), emptyMap(), emptyList())
                } else {
                    snapshot = result
                    EngineLog.channel("Editor").info("Индекс ассетов: {} файлов", result.all.size)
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
        path.endsWith(".gltf") || path.endsWith(".glb") -> AssetKind.MODEL
        path.startsWith("font/") && (path.endsWith(".json") || path.endsWith(".ttf") || path.endsWith(".otf")) -> AssetKind.FONT
        path.startsWith("fonts/") -> AssetKind.FONT
        path.startsWith("shaders/") -> AssetKind.SHADER
        path.startsWith("lang/") -> AssetKind.LANG
        path.endsWith(".png") -> AssetKind.TEXTURE
        else -> AssetKind.OTHER
    }

    private fun build(soundIds: List<ResourceLocation>): AssetSnapshot {
        val manager = Minecraft.getInstance().resourceManager
        val folders = HashMap<String, AssetFolder>()
        val all = ArrayList<AssetEntry>()

        val favoritesRoot = AssetFolder(FAVORITES_KEY, "Избранное", "star_filled")
        val modelsRoot = AssetFolder("models", "Модели SME", "model")
        val soundsRoot = AssetFolder("sound_events", "Звуковые события", "sound_event")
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
                EngineLog.channel("Editor").warn("Не удалось прочитать {}: {}", directory, e.toString())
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
            val animated = kind == AssetKind.TEXTURE && files.containsKey(ResourceLocation(location.namespace, location.path + ".mcmeta"))
            val entry = AssetEntry(location, kind, sourceOf(location.namespace, packId), packId, segments.last(), folder.key, animated)
            folder.assets += entry
            all += entry
            if (kind == AssetKind.MODEL) {
                ModelPreviews.modelName(location)?.let { name ->
                    val model = AssetEntry(location, AssetKind.MODEL, sourceOf(location.namespace, packId), packId, name, modelsRoot.key)
                    modelsRoot.assets += model
                }
            }
        }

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

        val roots = listOf(favoritesRoot, modelsRoot, soundsRoot, itemsRoot, blocksRoot) + filesRoot.values
        roots.forEach { register(it) }
        roots.forEach { countTotals(it) }
        return AssetSnapshot(roots, folders, all)
    }

    private fun countTotals(folder: AssetFolder): Int {
        folder.total = folder.assets.size + folder.folders.values.sumOf { countTotals(it) }
        return folder.total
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
            EngineLog.channel("Editor").warn("Не удалось прочитать избранное: {}", e.toString())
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
            EngineLog.channel("Editor").warn("Не удалось сохранить избранное: {}", e.toString())
        }
    }

    private val DIRECTORIES = listOf("textures", "sounds", "storymodengine", "font", "fonts", "shaders", "lang", "models", "blockstates", "particles", "texts")
}

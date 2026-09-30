package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.CommitTextField
import com.dimalab.storymodengine.client.editor.assetedit.DetailsSection
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.HeaderToggle
import com.dimalab.storymodengine.client.editor.assetedit.NumberInput
import com.dimalab.storymodengine.client.editor.assetedit.docs.RecipeDocument
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ChoiceDrag
import com.dimalab.storymodengine.client.editor.assetedit.recipe.ItemDrag
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeChoice
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredient
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeProblemLevel
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeStation
import com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeType
import com.dimalab.storymodengine.client.editor.assets.AssetIndex
import com.dimalab.storymodengine.client.editor.assets.AssetKind
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LazyColumn
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiDragOffer
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextOverflow
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.dragSource
import com.dimalab.storymodengine.client.ui.dropTarget
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.hovered
import com.dimalab.storymodengine.client.ui.onClick
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textOverflow
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha

private const val SLOT = 44f
private const val RESULT_SLOT = 52f
private const val ITEM = 32f
private const val RESULT_ITEM = 40f
private const val SLOT_GAP = 5f

@Composable
fun rememberRecipeParts(document: RecipeDocument): AssetEditorParts {
    if (!com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.contains(document.entry.key)) {
        com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.add(document.entry)
    }
    return recipeParts(document)
}

@Composable
private fun recipeParts(document: RecipeDocument): AssetEditorParts = AssetEditorParts(
    viewport = { RecipeBoard(document) },
    actions = { RecipeActions(document) },
    header = { RecipeHeader(com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.selectedDocument() ?: document) },
    left = { RecipePalette(document) },
    leftTitle = "Предметы",
    details = { RecipeInspector(com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.selectedDocument() ?: document) },
)

@Composable
private fun RecipeActions(document: RecipeDocument) {
    com.dimalab.storymodengine.client.editor.assetedit.BigToolButton("add", "Рецепт", "Создать рецепт и добавить на доску") {
        com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCreation.open()
    }
    val selected = com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.selected
    com.dimalab.storymodengine.client.editor.assetedit.BigToolButton(
        "close", "Убрать", "Убрать карточку с доски, файл останется", enabled = selected != null,
    ) {
        selected?.let { com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeWorkspace.remove(it) }
    }
    com.dimalab.storymodengine.client.editor.assetedit.BigToolButton("copy", "Дублировать", "Копия выбранного рецепта", enabled = selected != null) {
        com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeCatalog.duplicate(selected)
    }
}

@Composable
private fun RecipeHeader(document: RecipeDocument) {
    document.revision
    val spec = document.spec
    val type = RecipeType.of(spec.rawType)
    HeaderLabel("Тип")
    Dropdown(
        options = RecipeType.allTypeIds(),
        selected = spec.rawType,
        onSelect = { next ->
            val known = RecipeType.of(next)
            if (known != null) {
                document.setType(known)
            } else {
                document.root.addProperty("type", next)
                document.edited()
            }
        },
        label = { RecipeType.titleOf(it) },
        modifier = Modifier.width(UiLength.Px(200f)),
    )
    if (type != null && type.categories.isNotEmpty()) {
        HeaderLabel("Категория")
        Dropdown(
            options = type.categories,
            selected = spec.category.ifBlank { type.categories.last() },
            onSelect = {
                document.spec.category = it
                document.edited()
            },
            label = { categoryTitle(it) },
            modifier = Modifier.width(UiLength.Px(110f)),
        )
    }
    HeaderToggle("В книге рецептов", document.inRecipeBook) {
        document.inRecipeBook = !document.inRecipeBook
        document.edited()
    }
    if (type != null && type.hasNotification) {
        HeaderToggle("Уведомление", spec.notification) {
            document.spec.notification = !document.spec.notification
            document.edited()
        }
    }
}

@Composable
private fun RecipeViewport(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    val spec = document.spec
    val type = RecipeType.of(spec.rawType)
    Column(
        modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))
            .gap(UiSpacing.MD)
            .padding(UiSpacing.LG)
            .alignItems(UiAlign.CENTER, UiAlign.CENTER),
    ) {
        if (type == null) {
            EmptyHint("Неизвестный тип рецепта «${spec.rawType}»")
            return@Column
        }
        Text(type.title, modifier = Modifier.textStyle(UiTextRole.BODY_STRONG, colors.text))
        when (type.station) {
            RecipeStation.GRID -> GridStation(document)
            RecipeStation.SHAPELESS -> ShapelessStation(document)
            RecipeStation.COOKING -> CookingStation(document)
            RecipeStation.CUTTING -> CuttingStation(document)
            RecipeStation.SMITHING -> SmithingStation(document)
        }
        val fatal = document.problems.count { it.level == RecipeProblemLevel.ERROR }
        if (fatal > 0) {
            Text(
                "Ошибок: $fatal — рецепт не заработает",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.danger),
            )
        }
    }
}

@Composable
private fun GridStation(document: RecipeDocument) {
    Row(modifier = Modifier.gap(UiSpacing.LG).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
        Column(modifier = Modifier.gap(SLOT_GAP)) {
            for (row in 0 until 3) {
                Row(modifier = Modifier.gap(SLOT_GAP)) {
                    for (column in 0 until 3) {
                        val index = row * 3 + column
                        Slot(document, document.slot(index), index) { document.setSlot(index, it) }
                    }
                }
            }
        }
        Arrow()
        ResultSlot(document)
    }
}

@Composable
private fun ShapelessStation(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    val list = document.spec.shapelessIngredients().filter { !it.isEmpty }
    fun write(next: List<RecipeIngredient>) {
        document.spec.setShapelessIngredients(next.filter { !it.isEmpty })
        document.edited()
    }
    Row(modifier = Modifier.gap(UiSpacing.LG).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
        Column(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Row(modifier = Modifier.gap(SLOT_GAP)) {
                for ((index, ingredient) in list.withIndex()) {
                    Slot(document, ingredient, -1) { next ->
                        val updated = ArrayList(list)
                        updated[index] = next
                        write(updated)
                    }
                }
                if (list.size < 9) {
                    Slot(document, RecipeIngredient.EMPTY, -1) { next -> write(list + next) }
                }
            }
            Text(
                "Порядок не важен, до девяти ингредиентов",
                modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
        Arrow()
        ResultSlot(document)
    }
}

@Composable
private fun CookingStation(document: RecipeDocument) {
    Row(modifier = Modifier.gap(UiSpacing.LG).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
        SingleSlot(document, "ingredient")
        Arrow()
        ResultSlot(document)
    }
}

@Composable
private fun CuttingStation(document: RecipeDocument) {
    Row(modifier = Modifier.gap(UiSpacing.LG).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
        SingleSlot(document, "ingredient")
        Arrow()
        ResultSlot(document)
    }
}

@Composable
private fun SmithingStation(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    val type = RecipeType.of(document.spec.rawType)
    Row(modifier = Modifier.gap(UiSpacing.LG).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
        Column(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Text("Шаблон", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            SingleSlot(document, "template")
        }
        Column(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Text("Основа", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            SingleSlot(document, "base")
        }
        Column(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
            Text("Добавка", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
            SingleSlot(document, "addition")
        }
        if (type?.hasResult == true) {
            Arrow()
            ResultSlot(document)
        }
    }
}

@Composable
private fun SingleSlot(document: RecipeDocument, key: String) {
    Slot(document, document.spec.single(key), -1) { next ->
        document.spec.setSingle(key, next)
        document.edited()
    }
}

@Composable
private fun Arrow() {
    val colors = LocalUiTheme.current.colors
    Icon("chevron_right", 26f, colors.textMuted)
}

@Composable
private fun ResultSlot(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    val spec = document.spec
    val type = RecipeType.of(spec.rawType) ?: return
    Column(modifier = Modifier.gap(3f).alignItems(UiAlign.CENTER, UiAlign.CENTER)) {
        Text("Результат", modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.textMuted))
        SlotFrame(
            label = spec.resultItem,
            highlighted = false,
            size = RESULT_SLOT,
            itemSize = RESULT_ITEM,
            onDropItem = { id ->
                document.spec.resultItem = id
                document.edited()
            },
            onClear = {
                document.spec.resultItem = ""
                document.edited()
            },
        )
        if (type.hasResultCount || type.hasTopLevelCount) {
            Box(modifier = Modifier.width(UiLength.Px(60f))) {
                NumberInput(spec.resultCount.toDouble(), 0, true, min = 1.0, max = 64.0) { next ->
                    document.spec.resultCount = next.toInt()
                    document.edited()
                }
            }
        }
    }
}

@Composable
private fun Slot(document: RecipeDocument, ingredient: RecipeIngredient, selectable: Int, onSet: (RecipeIngredient) -> Unit) {
    SlotFrame(
        label = ingredient.primary.item ?: ingredient.primary.tag?.let { "#$it" } ?: "",
        badge = if (ingredient.choices.size > 1) "+" + (ingredient.choices.size - 1) else null,
        tag = !ingredient.primary.tag.isNullOrBlank(),
        highlighted = selectable >= 0 && document.selectedSlot == selectable,
        onSelect = { if (selectable >= 0) document.selectedSlot = selectable },
        onDropItem = { id -> onSet(ingredient.withPrimary(RecipeChoice.item(id))) },
        onClear = { onSet(RecipeIngredient.EMPTY) },
    )
}

@Composable
private fun SlotFrame(
    label: String,
    badge: String? = null,
    tag: Boolean = false,
    highlighted: Boolean = false,
    size: Float = SLOT,
    itemSize: Float = ITEM,
    onSelect: () -> Unit = {},
    onDropItem: (String) -> Unit,
    onClear: () -> Unit,
) {
    val colors = LocalUiTheme.current.colors
    Box(
        modifier = Modifier
            .size(UiLength.Px(size), UiLength.Px(size))
            .background(if (highlighted) withAlpha(colors.accent, 0x40) else colors.surfaceSunken)
            .border(1f, if (highlighted) colors.accent else colors.border, 3f)
            .cursor(UiCursorShape.POINTER)
            .hovered { border(1f, colors.accent, 3f) }
            .dropTarget(
                accepts = { payload -> payload is ItemDrag },
                onDrop = { payload, _ ->
                    val drag = payload as? ItemDrag ?: return@dropTarget false
                    onDropItem(drag.id)
                    true
                },
            )
            .onClick { event ->
                if (event.button == 1) onClear() else onSelect()
            }
            .alignItems(UiAlign.CENTER, UiAlign.CENTER),
    ) {
        if (label.isBlank()) {
            Icon("add", itemSize * 0.42f, withAlpha(colors.textDisabled, 0x80))
        } else if (tag) {
            Icon("content", itemSize * 0.62f, colors.accent)
        } else {
            Item(label, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(itemSize), UiLength.Px(itemSize)))
        }
        if (badge != null) {
            Text(badge, modifier = Modifier.textStyle(UiTextRole.CAPTION, colors.accent).textWrap(false))
        }
    }
}

@Composable
private fun RecipePalette(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    var query by remember { mutableStateOf("") }
    val snapshot = AssetIndex.snapshot
    val entries = remember(query, snapshot) {
        val needle = query.trim().lowercase()
        (snapshot?.all ?: emptyList())
            .asSequence()
            .filter { it.kind == AssetKind.ITEM || it.kind == AssetKind.BLOCK }
            .filter { needle.isEmpty() || it.id.toString().contains(needle) || displayName(it.id.toString()).lowercase().contains(needle) }
            .toList()
    }
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(UiSpacing.XS)) {
        TextField(
            query,
            { query = it },
            placeholder = "Поиск предмета",
            modifier = Modifier.width(UiLength.Percent(100f)).padding(UiSpacing.XS, UiSpacing.XS),
        )
        if (entries.isEmpty()) {
            Text("Ничего не найдено", modifier = Modifier.padding(UiSpacing.SM).textStyle(UiTextRole.CAPTION, colors.textMuted))
        } else {
            LazyColumn(gap = 1f, modifier = Modifier.width(UiLength.Percent(100f)).grow(1f)) {
                items(entries.size, key = { index -> entries[index].id.toString() }) { index ->
                    PaletteRow(document, entries[index].id.toString(), entries[index].id.path)
                }
            }
        }
    }
}

@Composable
private fun PaletteRow(document: RecipeDocument, id: String, name: String) {
    val colors = LocalUiTheme.current.colors
    Row(
        modifier = Modifier
            .width(UiLength.Percent(100f))
            .padding(UiSpacing.XS, 1f)
            .gap(UiSpacing.XS)
            .alignItems(UiAlign.START, UiAlign.CENTER)
            .cursor(UiCursorShape.POINTER)
            .hovered { background(colors.surfaceHover) }
            .dragSource { start ->
                if (start.button != 0) return@dragSource null
                UiDragOffer(ItemDrag(id)) {
                    Box(modifier = Modifier.padding(3f).borderRadius(3f).background(0xE0202630.toInt())) {
                        Item(id, tooltip = false, decorations = false)
                    }
                }
            }
            .onClick {
                val slot = document.selectedSlot
                if (slot in 0 until 9) {
                    document.setSlot(slot, document.slot(slot).withPrimary(RecipeChoice.item(id)))
                }
            },
    ) {
        Item(id, tooltip = true, decorations = false)
        Text(
            name,
            modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION).textOverflow(UiTextOverflow.ELLIPSIS),
        )
    }
}

@Composable
private fun RecipeInspector(document: RecipeDocument) {
    document.revision
    val colors = LocalUiTheme.current.colors
    val spec = document.spec
    val type = RecipeType.of(spec.rawType)
    Column(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).gap(0f).scrollable(vertical = true)) {
        if (type == null) {
            DetailsSection("Сырой JSON") {
                Text(
                    "Тип «${spec.rawType}» без визуального редактора — правьте JSON напрямую.",
                    modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
                RawJsonEditor(document)
            }
            return@Column
        }
        DetailsSection("Рецепт") {
            if (type.hasGroup) {
                FieldRow("Группа") {
                    CommitTextField(spec.group, true) {
                        document.spec.group = it
                        document.edited()
                    }
                }
            }
            if (type.hasExperience) {
                FieldRow("Опыт") {
                    NumberInput(spec.experience, 2, true, min = 0.0) {
                        document.spec.experience = it
                        document.edited()
                    }
                }
            }
            if (type.hasCookingTime) {
                FieldRow("Время, тиков") {
                    NumberInput(spec.cookingTime.toDouble(), 0, true, min = 1.0) {
                        document.spec.cookingTime = it.toInt()
                        document.edited()
                    }
                }
            }
        }
        if (type.station == RecipeStation.COOKING || type.station == RecipeStation.CUTTING) {
            DetailsSection("Ингредиент") {
                IngredientFields(document.spec.single("ingredient")) { next ->
                    document.spec.setSingle("ingredient", next)
                    document.edited()
                }
            }
        }
        if (type.station == RecipeStation.SMITHING) {
            for ((key, title) in listOf("template" to "Шаблон", "base" to "Основа", "addition" to "Добавка")) {
                DetailsSection(title) {
                    IngredientFields(document.spec.single(key)) { next ->
                        document.spec.setSingle(key, next)
                        document.edited()
                    }
                }
            }
        }
        if (type.station == RecipeStation.SHAPELESS) {
            val list = document.spec.shapelessIngredients().filter { !it.isEmpty }
            for ((index, ingredient) in list.withIndex()) {
                DetailsSection("Ингредиент ${index + 1}") {
                    IngredientFields(ingredient) { next ->
                        val updated = ArrayList(list)
                        updated[index] = next
                        document.spec.setShapelessIngredients(updated.filter { !it.isEmpty })
                        document.edited()
                    }
                }
            }
        }
        val slot = document.selectedSlot
        if (type.station == RecipeStation.GRID && slot in 0 until 9) {
            DetailsSection("Ячейка ${slot + 1}") {
                IngredientFields(document.slot(slot)) { next -> document.setSlot(slot, next) }
            }
        }
        if (type.hasResult && !type.resultIsString) {
            DetailsSection("Результат") {
                FieldRow("NBT") {
                    CommitTextField(spec.resultNbt, true) { next ->
                        document.spec.resultNbt = next
                        document.edited()
                    }
                }
                com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredientTypes.valid(spec.resultNbt)?.let { problem ->
                    Text(problem, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.danger))
                }
            }
        }
        DetailsSection("Условия загрузки") {
            for ((index, condition) in spec.conditionList().withIndex()) {
                Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                    Box(modifier = Modifier.grow(1f)) {
                        CommitTextField(
                            com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeJson.string(condition, "type") ?: "",
                            true,
                        ) { next ->
                            condition.addProperty("type", next)
                            document.edited()
                        }
                    }
                    Icon(
                        "delete", 8f, colors.textMuted,
                        modifier = Modifier.cursor(UiCursorShape.POINTER).onClick {
                            document.spec.removeCondition(index)
                            document.edited()
                        },
                    )
                }
            }
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                SmallButton("+ условие") {
                    document.spec.addCondition("forge:mod_loaded")
                    document.edited()
                }
            }
            Text(
                "Рецепт с ложным условием просто не загрузится, остальные не пострадают.",
                modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
            )
        }
        if (document.problems.isNotEmpty()) {
            DetailsSection("Проблемы") {
                for (problem in document.problems) {
                    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Icon(
                            if (problem.level == RecipeProblemLevel.ERROR) "close" else "info",
                            8f,
                            if (problem.level == RecipeProblemLevel.ERROR) colors.danger else colors.warning,
                        )
                        Text(
                            problem.message,
                            modifier = Modifier.grow(1f).textStyle(UiTextRole.CAPTION)
                                .foreground(if (problem.level == RecipeProblemLevel.ERROR) colors.danger else colors.textMuted),
                        )
                    }
                }
            }
        }
        DetailsSection("JSON") {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
                SmallButton("Копировать") {
                    net.minecraft.client.Minecraft.getInstance().keyboardHandler.clipboard =
                        com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.gson().toJson(document.root)
                    com.dimalab.storymodengine.client.editor.ui.EditorNotifications.success("Скопировано", "JSON рецепта в буфере обмена")
                }
            }
            JsonView(document.root)
        }
    }
}

@Composable
private fun RawJsonEditor(document: RecipeDocument) {
    val colors = LocalUiTheme.current.colors
    var draft by remember(document.revision) {
        mutableStateOf(com.dimalab.storymodengine.client.editor.assetedit.ProjectPack.gson().toJson(document.root))
    }
    var problem by remember(document.revision) { mutableStateOf<String?>(null) }
    TextField(
        draft,
        { next ->
            draft = next
            problem = try {
                val parsed = com.google.gson.JsonParser.parseString(next)
                if (!parsed.isJsonObject) "Ожидается объект JSON" else null
            } catch (e: Exception) {
                e.message ?: "JSON не разобран"
            }
        },
        modifier = Modifier.width(UiLength.Percent(100f)),
    )
    problem?.let {
        Text(it, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.danger))
    }
    Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
        SmallButton("Применить") {
            if (problem == null) {
                document.replaceRoot(com.google.gson.JsonParser.parseString(draft).asJsonObject)
            }
        }
    }
}

@Composable
private fun IngredientFields(ingredient: RecipeIngredient, onSet: (RecipeIngredient) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val primary = ingredient.primary
    FieldRow("Тип") {
        Dropdown(
            options = com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredientTypes.all,
            selected = primary.type,
            onSelect = { next -> onSet(ingredient.withPrimary(primary.withType(next))) },
            label = { com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredientTypes.title(it) },
            modifier = Modifier.width(UiLength.Percent(100f)),
        )
    }
    if (com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredientTypes.usesNbt(primary.type)) {
        FieldRow("NBT") {
            CommitTextField(primary.nbt, true) { next -> onSet(ingredient.withPrimary(primary.withNbt(next))) }
        }
        com.dimalab.storymodengine.client.editor.assetedit.recipe.RecipeIngredientTypes.valid(primary.nbt)?.let { problem ->
            Text(problem, modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.danger))
        }
    }
    FieldRow("Предмет") {
        CommitTextField(ingredient.primary.item ?: "", true) { next ->
            onSet(ingredient.withPrimary(if (next.isBlank()) RecipeChoice.EMPTY else RecipeChoice.item(next)))
        }
    }
    FieldRow("Тег") {
        CommitTextField(ingredient.primary.tag ?: "", true) { next ->
            onSet(ingredient.withPrimary(if (next.isBlank()) RecipeChoice.EMPTY else RecipeChoice.tag(next)))
        }
    }
    if (ingredient.choices.size > 1) {
        ChoiceList(ingredient, onSet)
    }
    FieldRow("Ещё вариант") {
        CommitTextField("", true) { next ->
            if (next.isNotBlank()) {
                val choice = if (next.startsWith("#")) RecipeChoice.tag(next.removePrefix("#")) else RecipeChoice.item(next)
                onSet(ingredient.plus(choice))
            }
        }
    }
}

@Composable
private fun ChoiceList(ingredient: RecipeIngredient, onSet: (RecipeIngredient) -> Unit) {
    val colors = LocalUiTheme.current.colors
    val owner = remember { Any() }
    val last = ingredient.choices.size - 1
    Text(
        "Варианты — подходит любой; первый показывается в слоте. Перетаскивайте за ручку или стрелками.",
        modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.CAPTION, colors.textMuted),
    )
    for ((index, choice) in ingredient.choices.withIndex()) {
        Row(
            modifier = Modifier
                .width(UiLength.Percent(100f))
                .padding(UiSpacing.XS, 1f)
                .gap(UiSpacing.XS)
                .alignItems(UiAlign.START, UiAlign.CENTER)
                .background(if (index == 0) withAlpha(colors.accent, 0x20) else 0)
                .hovered { background(colors.surfaceHover) }
                .dropTarget(
                    accepts = { payload -> payload is ChoiceDrag && payload.owner === owner && payload.index != index },
                    onDrop = { payload, _ ->
                        val drag = payload as? ChoiceDrag ?: return@dropTarget false
                        onSet(ingredient.move(drag.index, index))
                        true
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .cursor(UiCursorShape.POINTER)
                    .dragSource { start ->
                        if (start.button != 0) return@dragSource null
                        UiDragOffer(ChoiceDrag(owner, index)) {
                            Box(modifier = Modifier.padding(3f).borderRadius(3f).background(0xE0202630.toInt())) {
                                Text(choice.label, modifier = Modifier.textStyle(UiTextRole.CAPTION))
                            }
                        }
                    },
            ) {
                Icon("drag_handle", 8f, colors.textMuted)
            }
            if (!choice.item.isNullOrBlank() && choice.tag.isNullOrBlank()) {
                Item(choice.item, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(14f), UiLength.Px(14f)))
            } else {
                Icon("content", 10f, colors.accent)
            }
            Text(
                choice.label + if (index == 0) "  · основной" else "",
                modifier = Modifier.grow(1f).textWrap(false).textOverflow(UiTextOverflow.ELLIPSIS)
                    .textStyle(UiTextRole.CAPTION, if (index == 0) colors.text else colors.textMuted),
            )
            Icon(
                "chevron_up", 8f, if (index > 0) colors.textMuted else colors.textDisabled,
                modifier = Modifier.cursor(if (index > 0) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
                    .onClick { if (index > 0) onSet(ingredient.move(index, index - 1)) },
            )
            Icon(
                "chevron_down", 8f, if (index < last) colors.textMuted else colors.textDisabled,
                modifier = Modifier.cursor(if (index < last) UiCursorShape.POINTER else UiCursorShape.DEFAULT)
                    .onClick { if (index < last) onSet(ingredient.move(index, index + 1)) },
            )
            Icon(
                "delete", 8f, colors.textMuted,
                modifier = Modifier.cursor(UiCursorShape.POINTER).onClick { onSet(ingredient.without(index)) },
            )
        }
    }
}

private val displayNames = HashMap<String, String>()

private fun displayName(id: String): String = displayNames.getOrPut(id) {
    val location = net.minecraft.resources.ResourceLocation.tryParse(id) ?: return@getOrPut id
    val item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(location) ?: return@getOrPut id
    item.getDescription().string
}

private fun categoryTitle(id: String): String = when (id) {
    "building" -> "Стройка"
    "redstone" -> "Редстоун"
    "equipment" -> "Снаряжение"
    "food" -> "Еда"
    "blocks" -> "Блоки"
    "misc" -> "Разное"
    else -> id
}

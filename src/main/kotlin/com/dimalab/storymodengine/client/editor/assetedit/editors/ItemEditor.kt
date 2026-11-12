package com.dimalab.storymodengine.client.editor.assetedit.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.assetedit.AssetDocuments
import com.dimalab.storymodengine.client.editor.assetedit.AssetEditorParts
import com.dimalab.storymodengine.client.editor.assetedit.BigToolButton
import com.dimalab.storymodengine.client.editor.assetedit.EditorDocuments
import com.dimalab.storymodengine.client.editor.assetedit.EmptyHint
import com.dimalab.storymodengine.client.editor.assetedit.HeaderLabel
import com.dimalab.storymodengine.client.editor.assetedit.ProjectPack
import com.dimalab.storymodengine.client.editor.assetedit.docs.ItemDocument
import com.dimalab.storymodengine.client.editor.assetedit.docs.ScriptDocument
import com.dimalab.storymodengine.client.editor.assetedit.viewport3d.OrbitCamera
import com.dimalab.storymodengine.client.item.SmeItemRenderer
import com.dimalab.storymodengine.client.model.gpu.InstanceFlush
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Canvas
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Item
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.SegmentedControl
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiCursorShape
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.cursor
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.onDrag
import com.dimalab.storymodengine.client.ui.onPress
import com.dimalab.storymodengine.client.ui.onWheel
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import com.dimalab.storymodengine.common.item.ItemDefinition
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexSorting
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import org.joml.Matrix3f
import org.joml.Matrix4f

private val ITEM_BACKGROUNDS = listOf(0xFF1D2129.toInt(), 0xFF8B8B8B.toInt(), 0xFF5D8C3E.toInt(), 0xFF6B4A2F.toInt())
private val VIEWS = listOf("Инвентарь", "В руке", "1-е лицо", "На земле")
private val VIEW_CONTEXTS = listOf(ItemDisplayContext.GUI, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.GROUND)

private class ItemUi {
    var mode by mutableStateOf(0)
    var view by mutableStateOf(0)
    var background by mutableStateOf(0)
    var turntable = true
    val camera = OrbitCamera().apply {
        distance = 2.4f
        fov = 40f
    }
    var lastX = 0f
    var lastY = 0f
    var button = 0
    var lastNanos = 0L
}

private fun stackOf(document: ItemDocument): ItemStack? {
    if (!document.registered) return null
    val item = ForgeRegistries.ITEMS.getValue(document.itemId) ?: return null
    return ItemStack(item)
}

@Composable
fun rememberItemParts(document: ItemDocument): AssetEditorParts {
    if (document.error != null) return AssetEditorParts(viewport = { EmptyHint(document.error ?: "") })
    val ui = remember(document) { ItemUi() }
    document.revision
    val definition = document.definition
    return AssetEditorParts(
        actions = {
            BigToolButton("item", "/give", if (document.registered) "Выдать себе предмет" else "Предмет появится после перезапуска игры", enabled = document.registered) {
                Minecraft.getInstance().player?.connection?.sendCommand("give @s ${document.itemId} ${definition.maxStack()}")
            }
            BigToolButton("script", "Логика", "Открыть файл логики отдельной вкладкой") {
                ensureScriptFile(document)
                EditorDocuments.openEditor(document.scriptEntry())
            }
        },
        header = {
            SegmentedControl(listOf("Превью", "Логика"), ui.mode, { ui.mode = it }, segmentWidth = 58f)
            if (ui.mode == 0) {
                SegmentedControl(VIEWS, ui.view, { ui.view = it }, segmentWidth = 62f)
                SegmentedControl(listOf("Тёмный", "Светлый", "Трава", "Земля"), ui.background, { ui.background = it }, segmentWidth = 50f)
            }
            Box(modifier = Modifier.grow(1f))
            HeaderLabel(
                when {
                    !document.registered -> "новый id — в игре после перезапуска"
                    document.needsRestart -> "тип изменён — нужен перезапуск"
                    else -> "изменения применяются сразу"
                },
            )
        },
        viewport = {
            if (ui.mode == 1) {
                ItemLogic(document)
            } else {
                ItemPreview(document, ui)
            }
        },
    )
}

private fun ensureScriptFile(document: ItemDocument) {
    val id = document.scriptFileId
    if (ProjectPack.containsData(id) || ScriptDocument.hasDraft(id)) return
    val onServer = Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(id)?.isPresent == true
    if (onServer) return
    ScriptDocument.putDraft(id, logicTemplate(document))
}

private fun logicTemplate(document: ItemDocument): String {
    val story = "item_" + document.itemId.path.replace('/', '_')
    return """
        |story $story {
        |
        |    item ${document.itemId} {
        |        cooldown 1s
        |        on use {
        |            player.play_sound("minecraft:entity.experience_orb.pickup")
        |        }
        |        on hit {
        |        }
        |    }
        |}
        |""".trimMargin()
}

@Composable
private fun ItemLogic(document: ItemDocument) {
    val script = remember(document) {
        val seeded = run {
            val id = document.scriptFileId
            val had = ProjectPack.containsData(id) || ScriptDocument.hasDraft(id) ||
                Minecraft.getInstance().singleplayerServer?.resourceManager?.getResource(id)?.isPresent == true
            ensureScriptFile(document)
            !had
        }
        val doc = AssetDocuments.acquire(document.scriptEntry()) as? ScriptDocument
        doc?.onEdited = { document.markScriptChanged() }
        document.script = doc
        if (seeded && doc != null) document.markScriptChanged()
        doc
    }
    DisposableEffect(document) {
        onDispose {
            script?.onEdited = null
            if (document.script === script) document.script = null
            script?.let { AssetDocuments.release(it.entry.key) }
        }
    }
    if (script == null) {
        EmptyHint("Не удалось открыть файл логики")
        return
    }
    ScriptCodePane(script)
}

@Composable
private fun ItemPreview(document: ItemDocument, ui: ItemUi) {
    val colors = LocalUiTheme.current.colors
    val stack = remember(document, document.registered) { stackOf(document) }
    val definition = document.definition
    val background = ITEM_BACKGROUNDS[ui.background]
    if (ui.view == 0 && stack != null) {
        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(background)) {
            Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(14f).alignItems(UiAlign.CENTER, UiAlign.START)) {
                Item(stack, tooltip = true, decorations = false, modifier = Modifier.size(UiLength.Px(128f), UiLength.Px(128f)))
                Row(modifier = Modifier.gap(10f).alignItems(UiAlign.START, UiAlign.END)) {
                    for (size in listOf(16f, 32f, 48f)) {
                        Box(modifier = Modifier.size(UiLength.Px(size + 6f), UiLength.Px(size + 6f)).borderRadius(3f).background(withAlpha(0xFF000000.toInt(), 0x50)).border(1f, withAlpha(colors.border, 0x60), 3f)) {
                            Item(stack, tooltip = false, decorations = false, modifier = Modifier.size(UiLength.Px(size), UiLength.Px(size)).align(UiAlign.CENTER, UiAlign.CENTER))
                        }
                    }
                }
                Text(definition.name(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
            }
        }
        return
    }
    if (stack == null && !definition.usesModel()) {
        IconPreview(definition, background)
        return
    }
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
        Canvas(
            modifier = Modifier
                .size(UiLength.Percent(100f), UiLength.Percent(100f))
                .cursor(UiCursorShape.RESIZE_ALL)
                .onPress { event ->
                    ui.lastX = event.x
                    ui.lastY = event.y
                    ui.button = event.button
                }
                .onDrag { event ->
                    val dx = event.x - ui.lastX
                    val dy = event.y - ui.lastY
                    ui.lastX = event.x
                    ui.lastY = event.y
                    ui.turntable = false
                    if (ui.button == 0) ui.camera.orbit(dx, dy) else ui.camera.pan(dx, dy)
                }
                .onWheel { event ->
                    ui.camera.zoom(event.scrollAmount)
                    true
                },
        ) {
            rect(0f, 0f, width, height, background, gradientTo = withAlpha(0xFF000000.toInt(), 0xFF), gradientAngle = 90f)
            scene3D { w, h -> renderItemScene(document, stack, ui, VIEW_CONTEXTS[ui.view], w, h) }
            if (stack == null) {
                text("Превью модели без регистрации — в игре предмет появится после перезапуска", 8f, height - 14f, 0xFFB8BFCC.toInt(), 8f)
            }
        }
    }
}

@Composable
private fun IconPreview(definition: ItemDefinition, background: Int) {
    val icon = definition.icon().ifEmpty { "${definition.id().namespace}:item/${definition.id().path}" }
    val location = net.minecraft.resources.ResourceLocation.tryParse(icon)
    val texture = if (location == null) "" else "${location.namespace}:textures/${location.path}.png"
    Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f)).background(background)) {
        Column(modifier = Modifier.align(UiAlign.CENTER, UiAlign.CENTER).gap(10f).alignItems(UiAlign.CENTER, UiAlign.START)) {
            Canvas(modifier = Modifier.size(UiLength.Px(128f), UiLength.Px(128f))) {
                if (imageSize(texture) != null) {
                    image(texture, 0f, 0f, width, height)
                } else {
                    rect(0f, 0f, width, height, 0x40000000, 4f, 1f, 0x60FFFFFF)
                    text("нет текстуры", 30f, 58f, 0xFFB8BFCC.toInt(), 9f)
                }
            }
            Text(definition.name(), modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY_STRONG))
            Text("assets/${location?.namespace}/textures/${location?.path}.png", modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION))
            Text("Новый id — 3D-превью иконки появится после перезапуска", modifier = Modifier.padding(0f, 4f).textWrap(false).textStyle(UiTextRole.CAPTION))
        }
    }
}

private fun renderItemScene(document: ItemDocument, stack: ItemStack?, ui: ItemUi, context: ItemDisplayContext, widthPx: Int, heightPx: Int) {
    val now = System.nanoTime()
    if (ui.turntable && ui.lastNanos != 0L) ui.camera.yaw = (ui.camera.yaw + (now - ui.lastNanos) / 1_000_000_000f * 30f) % 360f
    ui.lastNanos = now
    val aspect = widthPx / heightPx.toFloat().coerceAtLeast(1f)
    RenderSystem.setProjectionMatrix(
        Matrix4f().setPerspective(Math.toRadians(ui.camera.fov.toDouble()).toFloat(), aspect, 0.05f, 100f),
        VertexSorting.DISTANCE_TO_ORIGIN,
    )
    Lighting.setupLevel(ui.camera.rotation())
    val pose = PoseStack()
    pose.last().pose().set(ui.camera.view())
    pose.last().normal().set(Matrix3f(ui.camera.rotation()))
    val buffers = Minecraft.getInstance().renderBuffers().bufferSource()
    if (stack != null) {
        Minecraft.getInstance().itemRenderer.renderStatic(stack, context, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, Minecraft.getInstance().level, 0)
    } else {
        pose.translate(-0.5f, -0.5f, -0.5f)
        SmeItemRenderer.instance().render(document.definition, context, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY)
    }
    buffers.endBatch()
    InstanceFlush.flushPending()
}

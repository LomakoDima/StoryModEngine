package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.common.text.RichTextDocument
import com.dimalab.storymodengine.common.text.RichTextMarkup
import kotlinx.coroutines.isActive
import com.dimalab.storymodengine.api.entity.NpcAnimationMode
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicies
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicy
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries

typealias UiContent = @Composable () -> Unit

@Composable
fun Layout(modifier: Modifier = Modifier, id: String? = null, measurePolicy: UiMeasurePolicy, content: UiContent = {}) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.LAYOUT) },
        update = {
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
            set(measurePolicy) { this.measurePolicy = it }
        },
        content = content,
    )
}

@Composable
fun Box(id: String? = null, mode: UiBoxMode = UiBoxMode.FREE, modifier: Modifier = Modifier, content: UiContent = {}) {
    Layout(modifier = modifier, id = id, measurePolicy = UiMeasurePolicies.box(mode), content = content)
}

@Composable
fun Column(id: String? = null, modifier: Modifier = Modifier, content: UiContent = {}) {
    Layout(modifier = modifier, id = id, measurePolicy = UiMeasurePolicies.Column, content = content)
}

@Composable
fun Row(id: String? = null, modifier: Modifier = Modifier, content: UiContent = {}) {
    Layout(modifier = modifier, id = id, measurePolicy = UiMeasurePolicies.Row, content = content)
}

@Composable
fun Grid(columns: Int, id: String? = null, modifier: Modifier = Modifier, content: UiContent = {}) {
    val policy = remember(columns) { UiMeasurePolicies.grid(columns) }
    Layout(modifier = modifier, id = id, measurePolicy = policy, content = content)
}

@Composable
fun FlowRow(id: String? = null, modifier: Modifier = Modifier, content: UiContent = {}) {
    Layout(modifier = modifier, id = id, measurePolicy = UiMeasurePolicies.Flow, content = content)
}

@Composable
fun Center(id: String? = null, modifier: Modifier = Modifier, content: UiContent = {}) {
    Layout(
        modifier = Modifier.alignItems(UiAlign.CENTER, UiAlign.CENTER).then(modifier),
        id = id,
        measurePolicy = UiMeasurePolicies.Row,
        content = content,
    )
}

@Composable
fun Spacer(grow: Float = 1f, modifier: Modifier = Modifier) {
    Box(modifier = Modifier.grow(grow).inputTransparent().then(modifier))
}

@Composable
fun Divider(vertical: Boolean = false, color: Int? = null, modifier: Modifier = Modifier) {
    val tint = color ?: LocalUiTheme.current.colors.borderSubtle
    val size = if (vertical) {
        Modifier.size(UiLength.Px(1f), UiLength.Percent(100f))
    } else {
        Modifier.size(UiLength.Percent(100f), UiLength.Px(1f))
    }
    Box(modifier = size.background(tint).inputTransparent().then(modifier))
}

@Composable
fun Text(value: String, id: String? = null, modifier: Modifier = Modifier, revealed: Int? = null) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.TEXT) },
        update = {
            set(value) { textValue = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
            set(revealed) { textRevealed = it }
        },
    )
}

@Composable
fun RichText(value: String, id: String? = null, modifier: Modifier = Modifier) {
    val document = remember(value) { RichTextMarkup.parse(value) }
    RichText(document, typewriter = null, id = id, modifier = modifier)
}

@Composable
fun RichText(document: RichTextDocument, typewriter: UiTypewriter?, id: String? = null, modifier: Modifier = Modifier) {
    if (typewriter != null) {
        val generation = typewriter.generation
        LaunchedEffect(typewriter, generation) {
            while (isActive && !typewriter.isComplete) {
                val now = withFrameNanos { it }
                typewriter.advance(now)
            }
        }
    }
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.RICH_TEXT) },
        update = {
            set(document) { richDocument = it }
            set(typewriter) { richTypewriter = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

@Composable
fun Image(source: String, id: String? = null, modifier: Modifier = Modifier) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.IMAGE) },
        update = {
            set(source) { imageSource = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

@Composable
fun Item(item: ItemStack, id: String? = null, tooltip: Boolean = true, decorations: Boolean = true, modifier: Modifier = Modifier) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.ITEM) },
        update = {
            set(item) { itemStack = it }
            set(tooltip) { itemTooltip = it }
            set(decorations) { itemDecorations = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

@Composable
fun Item(itemId: String, id: String? = null, tooltip: Boolean = true, decorations: Boolean = true, modifier: Modifier = Modifier) {
    val stack = remember(itemId) { stackFor(itemId) }
    Item(item = stack, id = id, tooltip = tooltip, decorations = decorations, modifier = modifier)
}

@Composable
fun Entity(
    entity: Entity,
    id: String? = null,
    rotation: UiEntityRotation = UiEntityRotation.FollowMouse,
    clip: String? = null,
    clipMode: NpcAnimationMode = NpcAnimationMode.LOOP,
    modifier: Modifier = Modifier,
) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.ENTITY) },
        update = {
            set(entity) { this.entity = it; this.entityNetworkId = null; this.npcName = null }
            set(rotation) { applyRotation(it) }
            set(clip) { entityClip = it }
            set(clipMode) { entityClipMode = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

@Composable
fun Entity(
    networkId: Int,
    id: String? = null,
    rotation: UiEntityRotation = UiEntityRotation.FollowMouse,
    clip: String? = null,
    clipMode: NpcAnimationMode = NpcAnimationMode.LOOP,
    modifier: Modifier = Modifier,
) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.ENTITY) },
        update = {
            set(networkId) { this.entityNetworkId = it; this.entity = null; this.npcName = null }
            set(rotation) { applyRotation(it) }
            set(clip) { entityClip = it }
            set(clipMode) { entityClipMode = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

@Composable
fun Npc(
    name: String,
    id: String? = null,
    rotation: UiEntityRotation = UiEntityRotation.FollowMouse,
    clip: String? = null,
    clipMode: NpcAnimationMode = NpcAnimationMode.LOOP,
    modifier: Modifier = Modifier,
) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.ENTITY) },
        update = {
            set(name) { this.npcName = it; this.entity = null; this.entityNetworkId = null }
            set(rotation) { applyRotation(it) }
            set(clip) { entityClip = it }
            set(clipMode) { entityClipMode = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

private fun UiNode.applyRotation(rotation: UiEntityRotation) {
    entityRotation = rotation
    if (rotation is UiEntityRotation.Drag) {
        entityYaw = rotation.initialYaw
        entityPitch = rotation.initialPitch
    }
}

class PopupScope internal constructor(private val onDismiss: (() -> Unit)?) {
    fun dismiss() {
        onDismiss?.invoke()
    }
}

@Composable
fun Popup(
    anchorBounds: UiRect? = null,
    alignment: UiPopupAlignment = UiPopupAlignment.BELOW_START,
    dismissOnOutside: Boolean = true,
    modal: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    id: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable PopupScope.() -> Unit,
) {
    val scope = remember(onDismiss) { PopupScope(onDismiss) }
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.POPUP) },
        update = {
            set(anchorBounds) { popupAnchor = it }
            set(alignment) { popupAlignment = it }
            set(dismissOnOutside) { popupDismissOnOutside = it }
            set(modal) { popupModal = it }
            set(onDismiss) { popupOnDismiss = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
        content = { scope.content() },
    )
}

@Composable
fun OverlayHost() {
}

private fun stackFor(rawId: String): ItemStack {
    val item = ForgeRegistries.ITEMS.getValue(idOf(rawId)) ?: return ItemStack.EMPTY
    return ItemStack(item)
}

private fun idOf(raw: String): ResourceLocation =
    if (raw.contains(":")) ResourceLocation(raw) else ResourceLocation("minecraft", raw)

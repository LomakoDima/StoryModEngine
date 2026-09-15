package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.api.entity.NpcAnimationMode
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicies
import com.dimalab.storymodengine.client.ui.layout.UiMeasurePolicy
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries

typealias UiContent = @Composable () -> Unit

/**
 * The base widget set — deliberately scoped to what v1 covers: no `tags`/`attributes` parameters
 * (those exist in HollowEngine purely for its Hss selector engine, which v1 does not have — styling
 * is the Kotlin `Modifier` chain only), `id` kept regardless (still useful for [Modifier.onPlaced]/
 * debugging and as a stable node identity independent of styling). No lazy-list widget — long
 * content is [Column]/[Row] + [Modifier.scrollable], matching HollowEngine's own lack of
 * virtualization for this same case.
 */

/** The low-level primitive every other widget here is built on — the same shape Compose's own `Layout`/`MeasurePolicy` exposes, so a screen can drop to a bespoke [UiMeasurePolicy] without engine changes. */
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

/** [columns] cells to a row, in reading order — see [UiMeasurePolicies.grid]. */
@Composable
fun Grid(columns: Int, id: String? = null, modifier: Modifier = Modifier, content: UiContent = {}) {
    val policy = remember(columns) { UiMeasurePolicies.grid(columns) }
    Layout(modifier = modifier, id = id, measurePolicy = policy, content = content)
}

/**
 * A label. [revealed] draws only that many characters while keeping the size and line breaks of the whole [value] — a
 * typewriter reveal that never resizes its box or moves a word to another line as it appears.
 */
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

/**
 * An item drawn at the node's size (16×16 unless sized otherwise), with its count, durability and cooldown badges scaled
 * along. [tooltip] shows the vanilla item tooltip while it is under the cursor.
 */
@Composable
fun Item(item: ItemStack, id: String? = null, tooltip: Boolean = true, modifier: Modifier = Modifier) {
    ComposeNode<UiNode, SmeUiApplier>(
        factory = { UiNode(UiNodeType.ITEM) },
        update = {
            set(item) { itemStack = it }
            set(tooltip) { itemTooltip = it }
            set(modifier) { this.modifier = it }
            set(id) { debugId = it }
        },
    )
}

/** `"minecraft:diamond"`-style shorthand — resolves once per distinct id via [remember], same "unqualified id defaults to minecraft" convention `BuiltinStoryCommands#id` already uses. */
@Composable
fun Item(itemId: String, id: String? = null, tooltip: Boolean = true, modifier: Modifier = Modifier) {
    val stack = remember(itemId) { stackFor(itemId) }
    Item(item = stack, id = id, tooltip = tooltip, modifier = modifier)
}

/**
 * An entity scaled to fit the node, standing on its bottom edge, turned according to [rotation]. An NPC is drawn by its own
 * renderer, with a pose of its own for this portrait; [clip] plays one of its model's clips here only (the NPC in the world
 * is unaffected), and `null` mirrors whatever the NPC itself is playing.
 */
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

/** Resolves lazily against the client level at render time — see `SmeUiRenderer` — rather than up front, since the entity may not have loaded into the client's level yet when this composes. */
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

/**
 * The NPC with script name [name], drawn like [Entity]. It is looked up among NPCs loaded near the player every frame; when
 * none is loaded, an NPC is built from the `npc "<name>" { }` template of that name instead — same model, skin, motion and
 * clips — so a dialogue or shop can show a character that is far away or not spawned yet. Draws nothing when neither exists.
 */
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

/** Runs only when the rotation setting itself changes, so a dragged entity keeps its angles across recompositions. */
private fun UiNode.applyRotation(rotation: UiEntityRotation) {
    entityRotation = rotation
    if (rotation is UiEntityRotation.Drag) {
        entityYaw = rotation.initialYaw
        entityPitch = rotation.initialPitch
    }
}

/** [dismiss] calls the very same [onDismiss] lambda [Popup] itself was configured with — outside-click/Escape auto-dismiss (`SmeUiInputController`) calls the underlying node's copy of that same lambda directly, so both paths are one lambda, not two. */
class PopupScope internal constructor(private val onDismiss: (() -> Unit)?) {
    fun dismiss() {
        onDismiss?.invoke()
    }
}

/**
 * Content drawn above everything else, next to an anchor: by default the node this `Popup` is composed inside
 * (following its on-screen position through transforms and scrolling), or [anchorBounds] in screen coordinates.
 * A click outside it, or Escape, calls [onDismiss] when [dismissOnOutside]; a [modal] popup shuts off input to
 * everything beneath it.
 */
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

/**
 * Emits nothing structural of its own. HollowEngine's own `OverlayHost()` marks an exact insertion
 * point in its render tree for where open popups draw; v1 instead always renders every currently
 * open [Popup] on top of everything else, unconditionally (see
 * [com.dimalab.storymodengine.client.ui.layout.UiLayoutPipeline]'s popup collection and
 * `render/SmeUiRenderer.kt`) — a deliberate v1 simplification, indistinguishable in practice since
 * nothing in this engine yet composes more than one screen's worth of content at a time. Kept as a
 * real call so existing/future screen code reads identically to HollowEngine's own.
 */
@Composable
fun OverlayHost() {
}

// The interactive widgets — Button, TextField, Checkbox, RadioGroup, Slider, ProgressBar, NumberField, Dropdown,
// Tooltip — live in `widgets/`, built from the primitives above.

private fun stackFor(rawId: String): ItemStack {
    val item = ForgeRegistries.ITEMS.getValue(idOf(rawId)) ?: return ItemStack.EMPTY
    return ItemStack(item)
}

private fun idOf(raw: String): ResourceLocation =
    if (raw.contains(":")) ResourceLocation(raw) else ResourceLocation("minecraft", raw)

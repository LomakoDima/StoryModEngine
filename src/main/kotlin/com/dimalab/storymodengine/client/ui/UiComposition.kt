package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Owns one real Compose [Composition]/[Recomposer]/[BroadcastFrameClock] per open screen — this,
 * not [UiNode] itself, is why depending on `androidx.compose.runtime` is worth it even without
 * `compose.ui`: real automatic recomposition on snapshot-state change (writing into a
 * `mutableStateMapOf`-backed [UiData], for instance), not hand-rolled dirty tracking.
 *
 * [Dispatchers.Unconfined] is deliberate, not a placeholder: every caller that can mutate
 * composition state here already runs on Minecraft's client main thread — packet handling is
 * enqueued onto it (`PacketContext.enqueue`, used by every `PacketHandler`), and so is
 * [com.dimalab.storymodengine.client.ui.screen.SmeUiScreen.render]'s own [sendFrame] call — so an
 * unconfined dispatcher keeps every recomposition on that same thread rather than hopping onto a
 * background one, without needing a hand-written single-thread dispatcher for v1.
 */
class UiComposition(private val root: UiNode) {

    private val job = Job()
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + job + clock)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val composition = Composition(SmeUiApplier(root), recomposer)

    init {
        // The Recomposer only reacts to snapshot-state writes while this coroutine is actively
        // running — it is the real engine behind automatic recomposition, not a passive object.
        scope.launch {
            recomposer.runRecomposeAndApplyChanges()
        }
    }

    fun setContent(content: @Composable () -> Unit) {
        composition.setContent(content)
    }

    /** Recomposes whatever state changed since the last frame and unblocks composables awaiting a frame (animations) — call once per rendered frame. */
    fun sendFrame(frameTimeNanos: Long) {
        // State written outside a snapshot (a click handler, a server patch, an animation step) lands in the
        // global snapshot, and the Recomposer only hears about it when apply notifications are sent. Nothing
        // else here sends them, so without this call such writes never recompose.
        Snapshot.sendApplyNotifications()
        clock.sendFrame(frameTimeNanos)
    }

    fun dispose() {
        composition.dispose()
        recomposer.close()
        job.cancel()
    }
}

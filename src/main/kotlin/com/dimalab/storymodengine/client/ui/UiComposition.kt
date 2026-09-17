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

class UiComposition(private val root: UiNode) {

    private val job = Job()
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + job + clock)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val composition = Composition(SmeUiApplier(root), recomposer)

    init {
        scope.launch {
            recomposer.runRecomposeAndApplyChanges()
        }
    }

    fun setContent(content: @Composable () -> Unit) {
        composition.setContent(content)
    }

    fun sendFrame(frameTimeNanos: Long) {
        Snapshot.sendApplyNotifications()
        clock.sendFrame(frameTimeNanos)
    }

    fun dispose() {
        composition.dispose()
        recomposer.close()
        job.cancel()
    }
}

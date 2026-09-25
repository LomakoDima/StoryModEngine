package com.dimalab.storymodengine.client.editor.world

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dimalab.storymodengine.client.editor.history.EditorCommand
import com.dimalab.storymodengine.client.editor.history.EditorHistory
import com.dimalab.storymodengine.common.network.Network
import com.dimalab.storymodengine.common.world.WorldSettingsApplyPacket
import com.dimalab.storymodengine.common.world.WorldSettingsRequestPacket
import net.minecraft.nbt.CompoundTag

class WorldSettingCommand(
    override val title: String,
    private val key: String?,
    private val before: CompoundTag,
    private var after: CompoundTag,
) : EditorCommand {
    override val icon: String get() = "settings"
    override val mergeKey: String? get() = key?.let { "world:$it" }

    override fun undo() = WorldSettingsClient.send(before)

    override fun redo() = WorldSettingsClient.send(after)

    override fun merge(next: EditorCommand): Boolean {
        if (next !is WorldSettingCommand || next.mergeKey != mergeKey) return false
        after = next.after
        return true
    }
}

object WorldSettingsClient {

    var state by mutableStateOf<CompoundTag?>(null)
        private set
    var message by mutableStateOf("")
        private set
    var messageAt = 0L
        private set

    private var lastRequest = 0L
    private var lastLive = 0L

    @JvmStatic
    fun onState(snapshot: CompoundTag, text: String) {
        state = snapshot
        if (text.isNotEmpty()) {
            message = text
            messageAt = System.currentTimeMillis()
        }
    }

    fun request(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastRequest < 900L) return
        lastRequest = now
        Network.sendToServer(WorldSettingsRequestPacket(0))
    }

    fun send(changes: CompoundTag) {
        Network.sendToServer(WorldSettingsApplyPacket(WorldSettingsApplyPacket.APPLY, "", changes))
    }

    fun live(changes: CompoundTag) {
        val now = System.currentTimeMillis()
        if (now - lastLive < 100L) return
        lastLive = now
        send(changes)
    }

    fun change(title: String, key: String?, before: CompoundTag, after: CompoundTag) {
        if (before == after) return
        send(after)
        EditorHistory.push(WorldSettingCommand(title, key, before, after))
    }

    fun action(action: String, name: String, changes: CompoundTag = CompoundTag()) {
        Network.sendToServer(WorldSettingsApplyPacket(action, name, changes))
    }

    fun rule(snapshot: CompoundTag, key: String): String? {
        val rules = snapshot.getList("rules", 10)
        for (i in 0 until rules.size) {
            val item = rules.getCompound(i)
            if (item.getString("key") == key) return item.getString("value")
        }
        return null
    }

    fun changeRule(title: String, key: String, before: String, after: String) {
        change(
            title, "rule:$key",
            CompoundTag().also { it.put("rules", CompoundTag().also { r -> r.putString(key, before) }) },
            CompoundTag().also { it.put("rules", CompoundTag().also { r -> r.putString(key, after) }) },
        )
    }
}

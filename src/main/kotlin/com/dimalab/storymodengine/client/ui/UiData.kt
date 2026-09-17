package com.dimalab.storymodengine.client.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import net.minecraft.nbt.ByteTag
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.FloatTag
import net.minecraft.nbt.IntTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag

class UiData(initial: CompoundTag) {

    private val values = mutableStateMapOf<String, Tag>().apply {
        for (key in initial.allKeys) {
            initial.get(key)?.let { put(key, it) }
        }
    }

    fun getString(key: String, default: String = ""): String =
        (values[key] as? StringTag)?.asString ?: default

    fun getInt(key: String, default: Int = 0): Int =
        (values[key] as? IntTag)?.asInt ?: default

    fun getFloat(key: String, default: Float = 0f): Float =
        (values[key] as? FloatTag)?.asFloat ?: default

    fun getBoolean(key: String, default: Boolean = false): Boolean =
        (values[key] as? ByteTag)?.let { it.asByte != 0.toByte() } ?: default

    fun getCompound(key: String): CompoundTag? = values[key] as? CompoundTag

    fun getList(key: String): List<CompoundTag> =
        (values[key] as? ListTag)?.filterIsInstance<CompoundTag>() ?: emptyList()

    fun applyPatch(patch: CompoundTag, removed: List<String>) {
        for (key in patch.allKeys) {
            patch.get(key)?.let { values[key] = it }
        }
        for (key in removed) {
            values.remove(key)
        }
    }
}

val LocalUiData = compositionLocalOf<UiData> {
    error("No UiData in scope — screen content must compose under CompositionLocalProvider(LocalUiData provides ...), see screen/SmeUiScreen.kt")
}

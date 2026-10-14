package com.dimalab.storymodengine.common.runtime

import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import java.nio.file.Path

enum class SmeSide { CLIENT, SERVER }

enum class SmeApply { NOT_MINE, APPLIED, NEEDS_FULL, FAILED }

class SmeChange @JvmOverloads constructor(
    val id: ResourceLocation,
    val packType: PackType,
    val path: Path? = null,
    val deleted: Boolean = false,
    val stamp: Long = System.currentTimeMillis(),
    val payload: Any? = null,
    val live: Boolean = false,
    val attempt: Int = 0,
) {
    val side: SmeSide get() = if (packType == PackType.CLIENT_RESOURCES) SmeSide.CLIENT else SmeSide.SERVER

    val key: String get() = packType.name + "|" + id

    fun retry(at: Long): SmeChange = SmeChange(id, packType, path, deleted, at, payload, live, attempt + 1)

    override fun toString(): String = id.toString()
}

interface SmeReloadDomain {
    val id: String
    val title: String
    val side: SmeSide
    fun accepts(change: SmeChange): Boolean
    fun apply(change: SmeChange): SmeApply
}

interface SmeApplyGroup {
    val id: String
    val title: String
    fun run(changes: List<SmeChange>)
}

class SmeRuntimeReport(
    val applied: Int,
    val domains: Set<String>,
    val failed: List<SmeChange>,
    val needsFull: List<SmeChange>,
    val side: SmeSide,
    val conflicts: List<SmeChange> = emptyList(),
    val groups: Set<String> = emptySet(),
    val retrying: Int = 0,
)

interface SmeRuntimeReporter {
    fun report(report: SmeRuntimeReport)
}

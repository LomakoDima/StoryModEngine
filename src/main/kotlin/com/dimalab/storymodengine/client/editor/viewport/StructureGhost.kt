package com.dimalab.storymodengine.client.editor.viewport

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.client.renderer.texture.TextureAtlas
import net.minecraft.core.BlockPos
import net.minecraft.core.Vec3i
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraftforge.client.model.data.ModelData
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper

object StructureGhost {

    const val SHELL_THRESHOLD = 8000
    private const val ALPHA = 0.55f

    class Template(val size: Vec3i, val blocks: List<Pair<BlockPos, BlockState>>, val total: Int) {
        val shell: Boolean get() = blocks.size < total
    }

    class Layout(val origin: BlockPos, val box: AABB)

    private val cache = HashMap<ResourceLocation, Template?>()

    fun invalidate() {
        cache.clear()
    }

    fun template(id: ResourceLocation): Template? {
        if (cache.containsKey(id)) return cache[id]
        val loaded = try {
            load(id)
        } catch (e: Exception) {
            null
        }
        cache[id] = loaded
        return loaded
    }

    private fun load(id: ResourceLocation): Template? {
        val server = Minecraft.getInstance().singleplayerServer ?: return null
        val template = server.structureManager.get(id).orElse(null) ?: return null
        val tag = template.save(CompoundTag())
        val paletteTag = if (tag.contains("palettes", Tag.TAG_LIST.toInt())) {
            tag.getList("palettes", Tag.TAG_LIST.toInt()).getList(0)
        } else {
            tag.getList("palette", Tag.TAG_COMPOUND.toInt())
        }
        val lookup = BuiltInRegistries.BLOCK.asLookup()
        val palette = (0 until paletteTag.size).map { NbtUtils.readBlockState(lookup, paletteTag.getCompound(it)) }
        val blocks = ArrayList<Pair<BlockPos, BlockState>>()
        val list = tag.getList("blocks", Tag.TAG_COMPOUND.toInt())
        for (i in 0 until list.size) {
            val entry = list.getCompound(i)
            val state = palette.getOrNull(entry.getInt("state")) ?: continue
            if (state.isAir || state.`is`(Blocks.STRUCTURE_VOID)) continue
            val pos = entry.getList("pos", Tag.TAG_INT.toInt())
            blocks += BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)) to state
        }
        val total = blocks.size
        val visible = if (total > SHELL_THRESHOLD) shell(blocks) else blocks
        return Template(template.size, visible, total)
    }

    private fun shell(blocks: List<Pair<BlockPos, BlockState>>): List<Pair<BlockPos, BlockState>> {
        val solid = HashSet<BlockPos>(blocks.size * 2)
        for ((pos, state) in blocks) if (state.canOcclude()) solid += pos
        return blocks.filter { (pos, _) -> net.minecraft.core.Direction.values().any { pos.relative(it) !in solid } }
    }

    fun layout(size: Vec3i, target: BlockPos, rotation: Rotation, mirror: Mirror): Layout {
        val a = StructureTemplate.transform(BlockPos.ZERO, mirror, rotation, BlockPos.ZERO)
        val b = StructureTemplate.transform(BlockPos(size.x - 1, size.y - 1, size.z - 1), mirror, rotation, BlockPos.ZERO)
        val minX = minOf(a.x, b.x)
        val maxX = maxOf(a.x, b.x)
        val minY = minOf(a.y, b.y)
        val maxY = maxOf(a.y, b.y)
        val minZ = minOf(a.z, b.z)
        val maxZ = maxOf(a.z, b.z)
        val origin = BlockPos(
            target.x - Math.floorDiv(minX + maxX, 2),
            target.y - minY,
            target.z - Math.floorDiv(minZ + maxZ, 2),
        )
        val box = AABB(
            (origin.x + minX).toDouble(), (origin.y + minY).toDouble(), (origin.z + minZ).toDouble(),
            (origin.x + maxX + 1).toDouble(), (origin.y + maxY + 1).toDouble(), (origin.z + maxZ + 1).toDouble(),
        )
        return Layout(origin, box)
    }

    fun render(id: ResourceLocation, target: BlockPos, rotation: Rotation, mirror: Mirror, poseStack: PoseStack, camera: Vec3): AABB? {
        val template = template(id) ?: return null
        val layout = layout(template.size, target, rotation, mirror)
        val minecraft = Minecraft.getInstance()
        val level = minecraft.level ?: return layout.box
        val buffers = minecraft.renderBuffers().bufferSource()
        val consumer = Translucent(buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)))
        val dispatcher = minecraft.blockRenderer
        val colors = minecraft.blockColors
        val light = LevelRenderer.getLightColor(level, BlockPos.containing(layout.box.center))
        for ((local, original) in template.blocks) {
            val state = original.mirror(mirror).rotate(rotation)
            if (state.renderShape != RenderShape.MODEL) continue
            val world = StructureTemplate.transform(local, mirror, rotation, BlockPos.ZERO).offset(layout.origin)
            val tint = colors.getColor(state, level, world, 0)
            val r = if (tint == -1) 1f else ((tint shr 16) and 0xFF) / 255f
            val g = if (tint == -1) 1f else ((tint shr 8) and 0xFF) / 255f
            val b = if (tint == -1) 1f else (tint and 0xFF) / 255f
            poseStack.pushPose()
            poseStack.translate(world.x - camera.x, world.y - camera.y, world.z - camera.z)
            dispatcher.modelRenderer.renderModel(
                poseStack.last(), consumer, state, dispatcher.getBlockModel(state), r, g, b, light, OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY, null,
            )
            poseStack.popPose()
        }
        buffers.endBatch(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS))
        return layout.box
    }

    private class Translucent(parent: VertexConsumer) : VertexConsumerWrapper(parent) {
        override fun color(r: Int, g: Int, b: Int, a: Int): VertexConsumer = super.color(r, g, b, (a * ALPHA).toInt())
    }
}

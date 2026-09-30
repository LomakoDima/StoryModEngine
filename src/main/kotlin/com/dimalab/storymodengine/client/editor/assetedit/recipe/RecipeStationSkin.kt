package com.dimalab.storymodengine.client.editor.assetedit.recipe

class RecipeSlotSpot(val role: RecipeSlotRole, val x: Int, val y: Int, val index: Int = 0)

enum class RecipeSlotRole { GRID, INGREDIENT, FUEL, TEMPLATE, BASE, ADDITION, RESULT }

class RecipeStationSkin(
    val texture: String,
    val windowWidth: Int,
    val windowHeight: Int,
    val slots: List<RecipeSlotSpot>,
    val note: String = "",
) {
    companion object {
        const val SHEET = 256f
        const val WINDOW_WIDTH = 176
        const val SLOT_SIZE = 16
        const val CONTENT_HEIGHT = 72
        const val EDGE_HEIGHT = 4
        const val EDGE_TOP = 162

        private const val CRAFTING = "minecraft:textures/gui/container/crafting_table.png"
        private const val FURNACE = "minecraft:textures/gui/container/furnace.png"
        private const val BLAST = "minecraft:textures/gui/container/blast_furnace.png"
        private const val SMOKER = "minecraft:textures/gui/container/smoker.png"
        private const val STONECUTTER = "minecraft:textures/gui/container/stonecutter.png"
        private const val SMITHING = "minecraft:textures/gui/container/smithing.png"

        private val grid: List<RecipeSlotSpot> = buildList {
            for (row in 0 until 3) {
                for (column in 0 until 3) {
                    add(RecipeSlotSpot(RecipeSlotRole.GRID, 30 + column * 18, 17 + row * 18, row * 3 + column))
                }
            }
            add(RecipeSlotSpot(RecipeSlotRole.RESULT, 124, 35))
        }

        private fun cooking(texture: String, note: String = "") = RecipeStationSkin(
            texture, 176, 166,
            listOf(
                RecipeSlotSpot(RecipeSlotRole.INGREDIENT, 56, 17),
                RecipeSlotSpot(RecipeSlotRole.FUEL, 56, 53),
                RecipeSlotSpot(RecipeSlotRole.RESULT, 116, 35),
            ),
            note,
        )

        fun of(type: RecipeType): RecipeStationSkin = when (type) {
            RecipeType.CRAFTING_SHAPED, RecipeType.CRAFTING_SHAPELESS -> RecipeStationSkin(CRAFTING, 176, 166, grid)
            RecipeType.SMELTING -> cooking(FURNACE)
            RecipeType.BLASTING -> cooking(BLAST)
            RecipeType.SMOKING -> cooking(SMOKER)
            RecipeType.CAMPFIRE_COOKING -> cooking(SMOKER, "У костра нет своего окна — показана коптильня")
            RecipeType.STONECUTTING -> RecipeStationSkin(
                STONECUTTER, 176, 166,
                listOf(
                    RecipeSlotSpot(RecipeSlotRole.INGREDIENT, 20, 33),
                    RecipeSlotSpot(RecipeSlotRole.RESULT, 143, 33),
                ),
            )
            RecipeType.SMITHING_TRANSFORM -> smithing(true)
            RecipeType.SMITHING_TRIM -> smithing(false)
        }

        private fun smithing(result: Boolean) = RecipeStationSkin(
            SMITHING, 176, 166,
            buildList {
                add(RecipeSlotSpot(RecipeSlotRole.TEMPLATE, 8, 48))
                add(RecipeSlotSpot(RecipeSlotRole.BASE, 26, 48))
                add(RecipeSlotSpot(RecipeSlotRole.ADDITION, 44, 48))
                if (result) add(RecipeSlotSpot(RecipeSlotRole.RESULT, 98, 48))
            },
            if (result) "" else "Отделка не даёт отдельного результата",
        )
    }
}

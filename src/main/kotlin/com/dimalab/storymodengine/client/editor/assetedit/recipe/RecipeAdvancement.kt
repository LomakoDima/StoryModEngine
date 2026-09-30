package com.dimalab.storymodengine.client.editor.assetedit.recipe

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.minecraft.resources.ResourceLocation

object RecipeAdvancement {

    fun recipeId(file: ResourceLocation): ResourceLocation =
        ResourceLocation(file.namespace, file.path.removePrefix("recipes/").removeSuffix(".json"))

    fun fileId(file: ResourceLocation): ResourceLocation =
        ResourceLocation(file.namespace, "advancements/recipes/" + file.path.removePrefix("recipes/"))

    fun build(file: ResourceLocation, spec: RecipeSpec): JsonObject {
        val recipe = recipeId(file).toString()
        val root = JsonObject()
        root.addProperty("parent", "minecraft:recipes/root")

        val criteria = JsonObject()
        val unlock = JsonObject()
        val unlockConditions = JsonObject()
        unlockConditions.addProperty("recipe", recipe)
        unlock.add("conditions", unlockConditions)
        unlock.addProperty("trigger", "minecraft:recipe_unlocked")
        criteria.add("has_the_recipe", unlock)

        val names = JsonArray()
        val trigger = ingredientTrigger(spec)
        if (trigger != null) {
            criteria.add("has_ingredient", trigger)
            names.add("has_ingredient")
        }
        names.add("has_the_recipe")
        root.add("criteria", criteria)

        val requirements = JsonArray()
        requirements.add(names)
        root.add("requirements", requirements)

        val rewards = JsonObject()
        val recipes = JsonArray()
        recipes.add(recipe)
        rewards.add("recipes", recipes)
        root.add("rewards", rewards)
        root.addProperty("sends_telemetry_event", false)
        return root
    }

    private fun ingredientTrigger(spec: RecipeSpec): JsonObject? {
        val choice = firstChoice(spec) ?: return null
        val predicate = JsonObject()
        if (!choice.tag.isNullOrBlank()) {
            predicate.addProperty("tag", choice.tag)
        } else {
            val items = JsonArray()
            items.add(choice.item ?: return null)
            predicate.add("items", items)
        }
        val list = JsonArray()
        list.add(predicate)
        val conditions = JsonObject()
        conditions.add("items", list)
        val criterion = JsonObject()
        criterion.add("conditions", conditions)
        criterion.addProperty("trigger", "minecraft:inventory_changed")
        return criterion
    }

    private fun firstChoice(spec: RecipeSpec): RecipeChoice? {
        val type = RecipeType.of(spec.rawType) ?: return null
        val candidates = when (type.station) {
            RecipeStation.GRID -> spec.readGrid()
            RecipeStation.SHAPELESS -> spec.shapelessIngredients()
            RecipeStation.COOKING, RecipeStation.CUTTING -> listOf(spec.single("ingredient"))
            RecipeStation.SMITHING -> listOf(spec.single("addition"), spec.single("base"), spec.single("template"))
        }
        return candidates.firstOrNull { !it.isEmpty }?.primary?.takeIf { !it.isEmpty }
    }
}

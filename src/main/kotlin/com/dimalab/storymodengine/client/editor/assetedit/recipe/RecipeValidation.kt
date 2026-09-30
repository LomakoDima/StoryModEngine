package com.dimalab.storymodengine.client.editor.assetedit.recipe

enum class RecipeProblemLevel { ERROR, WARNING }

class RecipeProblem(val level: RecipeProblemLevel, val message: String)

object RecipeValidation {

    fun check(spec: RecipeSpec): List<RecipeProblem> {
        val problems = ArrayList<RecipeProblem>()
        val type = RecipeType.of(spec.rawType)
        if (type == null) {
            problems += RecipeProblem(RecipeProblemLevel.ERROR, "Неизвестный тип «${spec.rawType}»")
            return problems
        }
        when (type.station) {
            RecipeStation.GRID -> checkGrid(spec, problems)
            RecipeStation.SHAPELESS -> checkShapeless(spec, problems)
            RecipeStation.COOKING -> {
                checkIngredient(spec.single("ingredient"), "Ингредиент", problems)
                if (spec.cookingTime <= 0) problems += RecipeProblem(RecipeProblemLevel.ERROR, "Время готовки должно быть больше нуля")
                if (spec.experience < 0.0) problems += RecipeProblem(RecipeProblemLevel.ERROR, "Опыт не может быть отрицательным")
            }
            RecipeStation.CUTTING -> checkIngredient(spec.single("ingredient"), "Ингредиент", problems)
            RecipeStation.SMITHING -> {
                checkIngredient(spec.single("template"), "Шаблон", problems)
                checkIngredient(spec.single("base"), "Основа", problems)
                checkIngredient(spec.single("addition"), "Добавка", problems)
            }
        }
        if (type.hasResult) {
            val result = spec.resultItem
            if (result.isBlank()) {
                problems += RecipeProblem(RecipeProblemLevel.ERROR, "Не задан результат")
            } else if (!RecipeJson.itemExists(result)) {
                problems += RecipeProblem(RecipeProblemLevel.ERROR, "Результат «$result» — неизвестный предмет")
            }
            if ((type.hasResultCount || type.hasTopLevelCount) && spec.resultCount !in 1..64) {
                problems += RecipeProblem(RecipeProblemLevel.ERROR, "Количество результата должно быть от 1 до 64")
            }
        }
        if (type.categories.isNotEmpty()) {
            val category = spec.category
            if (category.isNotBlank() && category !in type.categories) {
                problems += RecipeProblem(RecipeProblemLevel.WARNING, "Категория «$category» не подходит этому типу")
            }
        }
        return problems
    }

    fun fatal(problems: List<RecipeProblem>): Boolean = problems.any { it.level == RecipeProblemLevel.ERROR }

    private fun checkGrid(spec: RecipeSpec, problems: MutableList<RecipeProblem>) {
        val rows = spec.pattern
        if (rows.isEmpty()) {
            problems += RecipeProblem(RecipeProblemLevel.ERROR, "Пустая форма: поставьте хотя бы один ингредиент")
            return
        }
        if (rows.size > 3) problems += RecipeProblem(RecipeProblemLevel.ERROR, "В форме не больше трёх строк")
        val width = rows[0].length
        if (width !in 1..3) problems += RecipeProblem(RecipeProblemLevel.ERROR, "Ширина формы должна быть от одного до трёх")
        if (rows.any { it.length != width }) problems += RecipeProblem(RecipeProblemLevel.ERROR, "Строки формы разной длины")
        val used = rows.flatMap { it.toList() }.filter { it != ' ' }.toSet()
        if (used.isEmpty()) {
            problems += RecipeProblem(RecipeProblemLevel.ERROR, "Пустая форма: поставьте хотя бы один ингредиент")
            return
        }
        for (symbol in used) {
            val ingredient = spec.keyIngredient(symbol)
            if (ingredient.isEmpty) {
                problems += RecipeProblem(RecipeProblemLevel.ERROR, "Символ «$symbol» в форме без ингредиента")
            } else {
                checkIngredient(ingredient, "Символ «$symbol»", problems)
            }
        }
        val keys = RecipeJson.objOrNull(spec.root, "key")
        if (keys != null) {
            for (symbol in keys.keySet()) {
                if (symbol.length == 1 && symbol[0] !in used) {
                    problems += RecipeProblem(RecipeProblemLevel.WARNING, "Ингредиент «$symbol» не используется в форме")
                }
            }
        }
    }

    private fun checkShapeless(spec: RecipeSpec, problems: MutableList<RecipeProblem>) {
        val list = spec.shapelessIngredients().filter { !it.isEmpty }
        if (list.isEmpty()) {
            problems += RecipeProblem(RecipeProblemLevel.ERROR, "Нужен хотя бы один ингредиент")
            return
        }
        if (list.size > 9) problems += RecipeProblem(RecipeProblemLevel.ERROR, "Не больше девяти ингредиентов")
        for ((index, ingredient) in list.withIndex()) {
            checkIngredient(ingredient, "Ингредиент ${index + 1}", problems)
        }
    }

    private fun checkIngredient(ingredient: RecipeIngredient, label: String, problems: MutableList<RecipeProblem>) {
        if (ingredient.isEmpty) {
            problems += RecipeProblem(RecipeProblemLevel.ERROR, "$label не задан")
            return
        }
        for (choice in ingredient.choices) {
            if (choice.isEmpty) continue
            val tag = choice.tag
            if (!tag.isNullOrBlank()) {
                if (!RecipeJson.tagExists(tag)) {
                    problems += RecipeProblem(RecipeProblemLevel.WARNING, "$label: тег «$tag» не найден")
                }
                continue
            }
            if (!RecipeJson.itemExists(choice.item)) {
                problems += RecipeProblem(RecipeProblemLevel.ERROR, "$label: «${choice.item}» — неизвестный предмет")
            }
        }
    }
}

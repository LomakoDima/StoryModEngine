package com.dimalab.storymodengine.client.editor.assetedit.vfx

enum class VfxFieldType { SCALAR, FLOAT, INT, BOOL, VEC3, COLOR, CURVE, GRADIENT, CHOICE, TEXT, TEXTURE, MODEL, STRINGS, DIRECTION }

class VfxField(
    val key: String,
    val label: String,
    val type: VfxFieldType,
    val number: Double = 0.0,
    val min: Double = -1.0e6,
    val max: Double = 1.0e6,
    val flag: Boolean = false,
    val text: String = "",
    val choices: List<String> = emptyList(),
    val choiceTitles: Map<String, String> = emptyMap(),
    val illustrated: Boolean = false,
    val vector: FloatArray = floatArrayOf(0f, 0f, 0f),
    val hint: String? = null,
    val initial: com.google.gson.JsonElement? = null,
    val curveSources: List<String> = SPAWN_SOURCES,
    val simple: Boolean = false,
) {
    fun choiceTitle(value: String): String = choiceTitles[value] ?: value
}

val SPAWN_SOURCES = listOf("cycle", "emitter_age", "effect_time")
val LIFE_SOURCES = listOf("life", "cycle", "emitter_age", "effect_time")
val EFFECT_SOURCES = listOf("effect_time")

class VfxTypeSchema(val id: String, val title: String, val category: String, val fields: List<VfxField>)

object VfxFieldSchema {

    private fun scalar(
        key: String,
        label: String,
        value: Double,
        min: Double = -1.0e6,
        max: Double = 1.0e6,
        hint: String? = null,
        initial: Double? = null,
        sources: List<String> = SPAWN_SOURCES,
    ) = VfxField(key, label, VfxFieldType.SCALAR, number = value, min = min, max = max, hint = hint, initial = initial?.let { com.google.gson.JsonPrimitive(it) }, curveSources = sources)

    private fun float(key: String, label: String, value: Double, min: Double = -1.0e6, max: Double = 1.0e6, initial: Double? = null) =
        VfxField(key, label, VfxFieldType.FLOAT, number = value, min = min, max = max, initial = initial?.let { com.google.gson.JsonPrimitive(it) })

    private fun int(key: String, label: String, value: Double, min: Double = 0.0, max: Double = 1.0e6) =
        VfxField(key, label, VfxFieldType.INT, number = value, min = min, max = max)

    private fun bool(key: String, label: String, value: Boolean = false) =
        VfxField(key, label, VfxFieldType.BOOL, flag = value)

    private fun vec(key: String, label: String, x: Float = 0f, y: Float = 0f, z: Float = 0f, initial: FloatArray? = null) =
        VfxField(
            key, label, VfxFieldType.VEC3, vector = floatArrayOf(x, y, z),
            initial = initial?.let { values -> com.google.gson.JsonArray().also { array -> values.forEach { array.add(it) } } },
        )

    private fun color(key: String, label: String, value: String = "#FFFFFF") =
        VfxField(key, label, VfxFieldType.COLOR, text = value)

    private fun curve(key: String, label: String) = VfxField(key, label, VfxFieldType.CURVE)

    private fun gradient(key: String, label: String) = VfxField(key, label, VfxFieldType.GRADIENT)

    private fun choice(key: String, label: String, value: String, titles: Map<String, String>) =
        VfxField(key, label, VfxFieldType.CHOICE, text = value, choices = titles.keys.toList(), choiceTitles = titles)

    private fun blend(value: String) =
        VfxField(
            "blend",
            "Наложение",
            VfxFieldType.CHOICE,
            text = value,
            choices = BLEND.keys.toList(),
            choiceTitles = BLEND,
            illustrated = true,
        )

    private fun text(key: String, label: String, value: String = "") = VfxField(key, label, VfxFieldType.TEXT, text = value)

    private fun texture(key: String, label: String, value: String = "") = VfxField(key, label, VfxFieldType.TEXTURE, text = value)

    private val BLEND = mapOf("alpha" to "Прозрачность", "additive" to "Свечение", "cutout" to "Обрезка")
    private val ALIGN = mapOf("camera" to "К камере", "velocity" to "По скорости", "horizontal" to "Горизонтально", "axis" to "По оси Y")
    private val FILTER = mapOf("linear" to "Сглаженный", "nearest" to "Пиксельный")
    private val SPACE = mapOf("world" to "Мировое", "local" to "Локальное")

    val modules: List<VfxTypeSchema> = listOf(
        VfxTypeSchema("gravity", "Гравитация", "Движение", listOf(scalar("strength", "Сила", 9.8))),
        VfxTypeSchema("acceleration", "Ускорение", "Движение", listOf(vec("value", "Вектор", initial = floatArrayOf(0f, 1f, 0f)))),
        VfxTypeSchema("drag", "Сопротивление", "Движение", listOf(scalar("amount", "Коэффициент", 1.0, 0.0))),
        VfxTypeSchema(
            "orbit", "Орбита", "Движение",
            listOf(scalar("speed", "Скорость", 2.0), scalar("radius", "Радиус", -1.0), float("pull", "Притяжение", 2.0)),
        ),
        VfxTypeSchema(
            "noise", "Шум", "Движение",
            listOf(scalar("strength", "Сила", 1.0), float("frequency", "Частота", 0.8, 0.0), float("speed", "Скорость", 0.6, 0.0)),
        ),
        VfxTypeSchema(
            "curl_noise", "Curl-шум", "Движение",
            listOf(
                scalar("strength", "Сила", 1.0), float("frequency", "Частота", 0.4, 0.0),
                float("speed", "Скорость", 0.3, 0.0), int("octaves", "Октав", 2.0, 1.0, 4.0),
            ),
        ),
        VfxTypeSchema(
            "smoke_shading", "Объёмное затенение", "Движение",
            listOf(
                float("ambient", "Общий свет", 0.35, 0.0, 2.0), float("rim", "Подсветка края", 0.5, 0.0, 2.0),
                float("sun", "Направленный свет", 0.45, 0.0, 2.0), scalar("radius", "Радиус облака", 0.0, 0.0),
                float("response", "Плавность", 6.0, 0.1, 40.0), vec("light", "Направление света", 0f, 1f, 0f),
                float("normal_strength", "Кривизна нормали", 0.5, 0.0, 1.0),
            ),
        ),
        VfxTypeSchema(
            "vortex", "Вихрь", "Движение",
            listOf(
                vec("axis", "Ось", 0f, 1f, 0f), vec("center", "Центр"),
                scalar("speed", "Скорость", 3.0), scalar("pull", "Стяжка", 0.0), scalar("lift", "Подъём", 0.0),
                float("response", "Отклик", 4.0, 0.0),
            ),
        ),
        VfxTypeSchema(
            "attractor", "Притяжение к точке", "Движение",
            listOf(
                vec("point", "Точка"), scalar("strength", "Сила", 6.0), float("radius", "Радиус", 0.0, 0.0),
                choice("falloff", "Спад", "none", mapOf("none" to "Нет", "linear" to "Линейный", "smooth" to "Плавный", "inverse_square" to "Обратный квадрат")),
                float("kill_radius", "Радиус гибели", 0.0, 0.0),
            ),
        ),
        VfxTypeSchema(
            "wind", "Ветер", "Движение",
            listOf(
                vec("direction", "Направление", 1f, 0f, 0f), scalar("strength", "Сила", 2.0), scalar("turbulence", "Турбулентность", 0.0),
                float("gust", "Порывы", 0.3, 0.0, 1.0), float("gust_frequency", "Частота порывов", 0.35, 0.0),
                float("response", "Отклик", 1.5, 0.0), float("rain_boost", "Усиление в дождь", 0.0, 0.0),
                bool("global", "Брать направление мира"),
            ),
        ),
        VfxTypeSchema(
            "world_wind", "Ветер мира", "Движение",
            listOf(
                scalar("strength", "Множитель", 1.0), scalar("turbulence", "Турбулентность", 0.0),
                float("response", "Отклик", 1.5, 0.0), float("weather", "Влияние погоды", 0.5, 0.0), float("lift", "Подъём", 0.0),
            ),
        ),
        VfxTypeSchema(
            "follow_target", "Лететь к цели", "Движение",
            listOf(
                choice("target", "Цель", "player", mapOf("player" to "Игрок", "camera" to "Камера", "origin" to "Начало", "point" to "Точка", "attached" to "Носитель")),
                vec("point", "Точка"), float("height", "Высота", 1.0),
                scalar("speed", "Скорость", 4.0), float("steer", "Манёвренность", 3.0, 0.0),
                float("arrive_radius", "Радиус прибытия", 0.5, 0.0), bool("kill_on_arrive", "Гасить при прибытии"),
            ),
        ),
        VfxTypeSchema("speed_limit", "Ограничение скорости", "Движение", listOf(scalar("max", "Максимум", 5.0, 0.0), scalar("min", "Минимум", 0.0, 0.0))),
        VfxTypeSchema(
            "oscillate", "Колебание", "Движение",
            listOf(vec("axis", "Ось", 1f, 0f, 0f), scalar("amplitude", "Амплитуда", 0.3), float("frequency", "Частота", 1.0, 0.0), bool("random_phase", "Случайная фаза", true)),
        ),
        VfxTypeSchema("follow_emitter", "Следовать за эмиттером", "Движение", listOf(float("amount", "Доля", 1.0, 0.0, 1.0))),
        VfxTypeSchema("spin_by_speed", "Вращение от скорости", "Вид", listOf(float("factor", "Коэффициент", 90.0))),
        VfxTypeSchema(
            "rotation", "Поворот", "Вид",
            listOf(scalar("angle", "Угол", 0.0), scalar("speed", "Скорость", 0.0), bool("random_direction", "Случайное направление")),
        ),
        VfxTypeSchema("size_over_life", "Размер по жизни", "Кривые", listOf(curve("curve", "Кривая"))),
        VfxTypeSchema("alpha_over_life", "Прозрачность по жизни", "Кривые", listOf(curve("curve", "Кривая"))),
        VfxTypeSchema("velocity_over_life", "Скорость по жизни", "Кривые", listOf(curve("curve", "Кривая"))),
        VfxTypeSchema("color_over_life", "Цвет по жизни", "Кривые", listOf(gradient("gradient", "Градиент"))),
        VfxTypeSchema(
            "color_by_height", "Цвет по высоте", "Кривые",
            listOf(color("from", "Снизу"), color("to", "Сверху"), scalar("height", "Высота", 1.0), float("offset", "Смещение", 0.0)),
        ),
        VfxTypeSchema(
            "color_by_speed", "Цвет по скорости", "Кривые",
            listOf(gradient("gradient", "Градиент"), float("min_speed", "Мин. скорость", 0.0, 0.0), float("max_speed", "Макс. скорость", 5.0, 0.0), bool("alpha", "Менять прозрачность")),
        ),
        VfxTypeSchema(
            "collision", "Столкновение с блоками", "Мир",
            listOf(
                choice("mode", "Режим", "bounce", mapOf("bounce" to "Отскок", "stop" to "Остановка", "kill" to "Гибель")),
                float("bounce", "Упругость", 0.4, 0.0, 1.0), float("friction", "Трение", 0.7, 0.0, 1.0), int("every", "Каждые N шагов", 1.0, 1.0, 20.0),
            ),
        ),
        VfxTypeSchema(
            "entity_collision", "Столкновение с сущностями", "Мир",
            listOf(
                choice("mode", "Режим", "bounce", mapOf("bounce" to "Отскок", "stop" to "Остановка", "kill" to "Гибель", "stick" to "Прилипание")),
                float("bounce", "Упругость", 0.5, 0.0, 1.0), int("every", "Каждые N шагов", 2.0, 1.0, 20.0),
                choice("targets", "Цели", "living", mapOf("living" to "Живые", "players" to "Игроки", "all" to "Все")),
                bool("ignore_attached", "Игнорировать носителя", true), float("padding", "Запас", 0.05, 0.0), float("push", "Импульс", 1.0, 0.0),
                float("max_range", "Радиус поиска", 24.0, 1.0, 128.0),
            ),
        ),
        VfxTypeSchema(
            "kill_zone", "Зона гибели", "Мир",
            listOf(
                choice("zone", "Форма", "below", mapOf("box" to "Куб", "sphere" to "Сфера", "below" to "Ниже", "above" to "Выше")),
                vec("center", "Центр"), vec("size", "Размер", 4f, 4f, 4f), float("radius", "Радиус", 4.0, 0.0),
                float("height", "Высота", 0.0), bool("inside", "Внутри зоны", true), bool("world", "Мировые координаты"),
            ),
        ),
    )

    val shapes: List<VfxTypeSchema> = listOf(
        VfxTypeSchema("point", "Точка", "", listOf(vec("offset", "Смещение"))),
        VfxTypeSchema("sphere", "Сфера", "", listOf(scalar("radius", "Радиус", 0.0, 0.0, initial = 1.0), float("inner_radius", "Внутр. радиус", 0.0, 0.0), bool("surface", "Только поверхность"), vec("offset", "Смещение"))),
        VfxTypeSchema("hemisphere", "Полусфера", "", listOf(scalar("radius", "Радиус", 0.0, 0.0, initial = 1.0), bool("surface", "Только поверхность"), vec("offset", "Смещение"))),
        VfxTypeSchema("circle", "Круг", "", listOf(scalar("radius", "Радиус", 0.0, 0.0, initial = 1.0), float("inner_radius", "Внутр. радиус", 0.0, 0.0), bool("surface", "Только кромка"), vec("offset", "Смещение"))),
        VfxTypeSchema(
            "sector", "Сектор", "",
            listOf(scalar("radius", "Радиус", 0.0, 0.0, initial = 1.0), float("inner_radius", "Внутр. радиус", 0.0, 0.0), float("angle", "Угол", 25.0, 1.0, 360.0, initial = 60.0), bool("surface", "Только кромка"), scalar("yaw", "Поворот Y", 0.0), vec("offset", "Смещение")),
        ),
        VfxTypeSchema(
            "cone", "Конус", "",
            listOf(scalar("radius", "Радиус", 0.0, 0.0, initial = 0.5), float("angle", "Угол", 25.0, 0.0, 89.0), float("length", "Длина", 0.0, 0.0), bool("surface", "Только кромка"), vec("offset", "Смещение")),
        ),
        VfxTypeSchema("box", "Куб", "", listOf(vec("size", "Размер", 1f, 1f, 1f), bool("surface", "Только грани"), vec("offset", "Смещение"))),
        VfxTypeSchema(
            "box_edges", "Рёбра куба", "",
            listOf(vec("size", "Размер", 1f, 1f, 1f), choice("edges", "Рёбра", "all", mapOf("all" to "Все", "horizontal" to "Горизонтальные", "vertical" to "Вертикальные", "top" to "Верх", "bottom" to "Низ")), vec("offset", "Смещение")),
        ),
        VfxTypeSchema(
            "points", "Точки из файла", "",
            listOf(scalar("radius", "Масштаб", 1.0, 0.0), float("inner_radius", "Разброс", 0.0, 0.0), vec("offset", "Смещение")),
        ),
        VfxTypeSchema("box_corners", "Углы куба", "", listOf(vec("size", "Размер", 1f, 1f, 1f), vec("offset", "Смещение"))),
        VfxTypeSchema(
            "lightning", "Молния", "",
            listOf(
                float("length", "Длина", 0.5, 0.5, initial = 16.0), int("segments", "Сегментов", 24.0, 2.0, 128.0), int("branches", "Ветвей", 0.0, 0.0, 32.0),
                scalar("radius", "Разброс", 0.0, 0.0, initial = 1.0), scalar("seed", "Зерно", 0.0),
                choice("edges", "Что излучать", "all", mapOf("all" to "Всё", "main" to "Основной канал", "branches" to "Ветви", "points" to "Точки")),
                scalar("pitch", "Наклон", 0.0), scalar("yaw", "Поворот", 0.0), vec("offset", "Смещение"),
            ),
        ),
        VfxTypeSchema(
            "mesh", "Поверхность модели", "",
            listOf(
                choice("source", "Источник", "attached", mapOf("attached" to "Носитель эффекта", "model" to "Модель по имени")),
                VfxField("model", "Модель", VfxFieldType.MODEL), VfxField("nodes", "Узлы (через запятую)", VfxFieldType.STRINGS),
                choice("edges", "Режим", "surface", mapOf("surface" to "По поверхности", "vertices" to "По вершинам")),
                scalar("radius", "Масштаб", 1.0, 0.0), vec("offset", "Смещение"),
            ),
        ),
    )

    val renderers: List<VfxTypeSchema> = listOf(
        VfxTypeSchema(
            "sprite", "Спрайт", "",
            listOf(
                texture("texture", "Текстура"), blend("alpha"), choice("align", "Ориентация", "camera", ALIGN),
                int("columns", "Флипбук: колонок", 1.0, 1.0, 64.0), int("rows", "Флипбук: строк", 1.0, 1.0, 64.0),
                float("soft", "Мягкие края, бл.", 0.0, 0.0, 4.0), float("glow", "Свечение", 0.0, 0.0, 4.0),
                bool("emissive", "Светится"), float("stretch", "Растяжение", 0.1, 0.0), float("length", "Длина квада", 0.0, 0.0),
                int("frames", "Кадров", 1.0, 1.0, 256.0), float("fps", "Кадров/с", 0.0, 0.0), bool("random_start", "Случайный кадр"),
                bool("frame_blend", "Перетекание кадров"), float("frame_blend_distance", "Дальность перетекания", 48.0, 0.0),
                bool("cast_shadow", "Отбрасывает тень", true),
                choice("filter", "Фильтр", "linear", FILTER),
            ),
        ),
        VfxTypeSchema(
            "trail", "Трейл", "",
            listOf(
                texture("texture", "Текстура"), int("length", "Точек", 16.0, 2.0, 96.0), int("sample_every", "Запись каждые N шагов", 1.0, 1.0, 10.0),
                float("width", "Ширина", 0.2, 0.0), curve("width_over_trail", "Ширина по длине"), curve("alpha_over_trail", "Прозрачность по длине"),
                gradient("color_over_trail", "Цвет по длине"), blend("alpha"), bool("emissive", "Светится"),
                float("soft", "Мягкие края, бл.", 0.0, 0.0, 4.0), float("glow", "Свечение", 0.0, 0.0, 4.0),
                float("tile", "Тайлинг", 0.0, 0.0), bool("use_size", "Учитывать размер частицы", true), float("min_distance", "Мин. шаг", 0.01, 0.0),
                choice("filter", "Фильтр", "linear", FILTER),
            ),
        ),
        VfxTypeSchema(
            "beam", "Луч", "",
            listOf(
                texture("texture", "Текстура"),
                choice("to", "Куда", "target", mapOf("target" to "К цели эффекта", "velocity" to "По скорости")),
                float("length", "Длина", 16.0, 0.0), int("segments", "Сегментов", 12.0, 1.0, 128.0), float("width", "Ширина", 0.4, 0.0),
                curve("width_over_beam", "Ширина по лучу"), curve("alpha_over_beam", "Прозрачность по лучу"), gradient("color_over_beam", "Цвет по лучу"),
                float("jitter", "Дрожание", 0.0, 0.0), float("jitter_speed", "Скорость дрожания", 6.0, 0.0), float("jitter_frequency", "Частота дрожания", 1.3, 0.0),
                float("arc", "Провис", 0.0), blend("additive"), bool("emissive", "Светится", true),
                float("soft", "Мягкие края, бл.", 0.0, 0.0, 4.0), float("glow", "Свечение", 0.0, 0.0, 4.0),
                float("tile", "Тайлинг", 0.0, 0.0), float("scroll", "Прокрутка", 0.0),
            ),
        ),
        VfxTypeSchema(
            "mesh", "Модель", "",
            listOf(
                VfxField("model", "Модель", VfxFieldType.MODEL), float("scale", "Масштаб", 1.0, 0.0),
                choice("align", "Ориентация", "random", mapOf("random" to "Случайная ось", "velocity" to "По скорости", "upright" to "Вертикально", "none" to "Без поворота")),
                bool("emissive", "Светится"), bool("centered", "Центровать", true), int("max_meshes", "Лимит моделей", 300.0, 1.0, 4000.0),
            ),
        ),
    )

    val emitterFields: List<VfxField> = listOf(
        text("name", "Имя"),
        bool("enabled", "Включён", true),
        VfxField("delay", "Задержка", VfxFieldType.SCALAR, number = 0.0, min = 0.0, simple = true, hint = "«Случайно» — каждый запуск стартует в своё время из диапазона"),
        float("duration", "Длительность", 1.0, 0.0),
        bool("loop", "Зациклен"),
        int("loop_count", "Повторов (0 — без конца)", 0.0, 0.0, 9999.0),
        VfxField("loop_delay", "Пауза между циклами", VfxFieldType.SCALAR, number = 0.0, min = 0.0, simple = true),
        float("prewarm", "Прогрев, с", 0.0, 0.0, 5.0),
        choice("on_stop", "При остановке эффекта", "finish", mapOf("finish" to "Частицы доживают", "clear" to "Сразу исчезают")),
        int("max", "Лимит частиц", 500.0, 1.0, 1000000.0),
        choice("space", "Пространство", "world", SPACE),
        bool("sort", "Сортировать по глубине"),
        choice("simulation", "Симуляция", "auto", mapOf("auto" to "Авто (GPU, если можно)", "cpu" to "CPU", "gpu" to "GPU (compute)")),
    )

    val spawnFields: List<VfxField> = listOf(
        scalar("rate", "Частиц в секунду", 0.0, 0.0),
        scalar("rate_over_distance", "Частиц на блок пути", 0.0, 0.0, hint = "Когда эффект движется: ровный шлейф за снарядом или персонажем"),
    )

    val subRuleFields: Map<String, List<VfxField>> = VfxSubEmitters.TRIGGERS.keys.associateWith { trigger ->
        val list = ArrayList<VfxField>()
        list += scalar("count", VfxSubEmitters.countLabel(trigger), VfxSubEmitters.defaultCount(trigger).toDouble(), 0.0)
        list += float("chance", "Шанс", 1.0, 0.0, 1.0)
        list += choice("orient", "Направление", "world", VfxSubEmitters.ORIENT)
        if (VfxSubEmitters.continuous(trigger)) {
            list += int("max_per_step", "С одной частицы за шаг", 64.0, 1.0, 256.0)
        }
        if (trigger == "over_time") list += float("spacing", "Не чаще, чем раз в (блоков)", 0.0, 0.0)
        list += int("limit", "Лимит за шаг на всех", 4096.0, 1.0, 4096.0)
        list
    }

    val subInheritFields: List<VfxField> = VfxSubEmitters.INHERIT.map { (key, label) ->
        if (key == "velocity") float(key, label, 0.0, -2.0, 2.0) else float(key, label, 0.0, 0.0, 1.0)
    }

    val burstFields: List<VfxField> = listOf(
        float("time", "Время", 0.0, 0.0),
        scalar("count", "Количество", 10.0, 0.0),
        int("cycles", "Повторов", 1.0, 1.0, 999.0),
        float("interval", "Интервал", 0.0, 0.0),
        float("chance", "Шанс", 1.0, 0.0, 1.0),
    )

    val initFields: List<VfxField> = listOf(
        scalar("lifetime", "Время жизни", 1.0, 0.0),
        scalar("size", "Размер", 0.25, 0.0, sources = LIFE_SOURCES),
        scalar("rotation", "Поворот", 0.0),
        scalar("angular_velocity", "Вращение", 0.0),
        color("color", "Цвет"),
        scalar("alpha", "Прозрачность", 1.0, 0.0, 1.0, sources = LIFE_SOURCES),
    )

    val velocityFields: List<VfxField> = listOf(
        VfxField("direction", "Направление", VfxFieldType.DIRECTION, text = "shape"),
        float("cone", "Разброс, °", 0.0, 0.0, 180.0),
        scalar("speed", "Скорость", 0.0, sources = LIFE_SOURCES),
        vec("add", "Добавить вектор"),
        float("inherit", "Наследовать от эмиттера", 0.0, 0.0, 1.0),
    )

    val effectFields: List<VfxField> = listOf(
        int("max", "Лимит частиц эффекта", 4000.0, 1.0, 20000.0),
        choice("priority", "Приоритет", "normal", mapOf("low" to "Низкий", "normal" to "Обычный", "high" to "Высокий", "critical" to "Критический")),
    )

    val cullFields: List<VfxField> = listOf(
        float("distance", "Дистанция отсечения", 96.0, 4.0, 512.0),
        choice("simulate", "Симуляция вдали", "near", mapOf("near" to "Только вблизи", "always" to "Всегда")),
    )

    val screenNodeFields: List<VfxField> = listOf(
        float("strength", "Сила", 0.6, 0.0, 1.0),
        float("radius", "Радиус, бл.", 12.0, 0.5, 256.0),
        float("fade", "Затухание", 0.35, 0.0, 1.0),
    )

    fun screenEffectField(selected: String): VfxField {
        val titles = com.dimalab.storymodengine.client.postfx.PostFxRegistry.all().associate { it.id to it.title }
        return VfxField(
            "effect", "Эффект", VfxFieldType.CHOICE,
            text = selected, choices = titles.keys.toList(), choiceTitles = titles,
        )
    }

    fun screenParamFields(effect: String): List<VfxField> {
        val definition = com.dimalab.storymodengine.client.postfx.PostFxRegistry.of(effect) ?: return emptyList()
        return definition.params.map { param ->
            when (param.type) {
                com.dimalab.storymodengine.client.postfx.PostFxParamType.FLOAT ->
                    VfxField(
                        param.key, param.label, VfxFieldType.FLOAT,
                        number = param.default[0].toDouble(), min = param.min.toDouble(), max = param.max.toDouble(),
                    )
                com.dimalab.storymodengine.client.postfx.PostFxParamType.COLOR ->
                    VfxField(param.key, param.label, VfxFieldType.COLOR, text = hexOf(param.default))
                com.dimalab.storymodengine.client.postfx.PostFxParamType.VEC2 ->
                    VfxField(
                        param.key, param.label, VfxFieldType.VEC3,
                        vector = floatArrayOf(param.default[0], param.default[1], 0f),
                    )
            }
        }
    }

    private fun hexOf(rgba: FloatArray): String {
        fun byte(value: Float) = (value.coerceIn(0f, 1f) * 255f).toInt()
        val a = if (rgba.size > 3) byte(rgba[3]) else 255
        return "#%02X%02X%02X%02X".format(a, byte(rgba[0]), byte(rgba[1]), byte(rgba[2]))
    }

    val materialFields: List<VfxField> = listOf(
        texture("texture", "Текстура"), blend("alpha"), color("color", "Цвет"),
        float("alpha", "Непрозрачность", 1.0, 0.0, 1.0), bool("emissive", "Светится", true),
        float("soft", "Мягкие края, бл.", 0.0, 0.0, 4.0), float("glow", "Свечение", 0.0, 0.0, 4.0),
        choice("filter", "Фильтр", "linear", FILTER),
        float("tile_u", "Тайлинг U", 1.0), float("tile_v", "Тайлинг V", 1.0),
        float("scroll_u", "Прокрутка U", 0.0), float("scroll_v", "Прокрутка V", 0.0),
        int("frame", "Кадр флипбука", 0.0, 0.0, 4096.0), float("fps", "Кадров/с", 0.0, 0.0),
    )

    fun objectFields(kind: com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind): List<VfxField> = when (kind) {
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.PLANE -> listOf(vec("size", "Размер", 1f, 1f, 0f))
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CUBE -> listOf(vec("size", "Размер", 1f, 1f, 1f))
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SPHERE -> listOf(
            float("radius", "Радиус", 1.0, 0.0), int("segments", "Сегментов", 24.0, 3.0, 128.0), int("rings", "Колец", 12.0, 2.0, 64.0),
        )
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CYLINDER -> listOf(
            float("radius", "Радиус", 1.0, 0.0), float("height", "Высота", 2.0, 0.0),
            int("segments", "Сегментов", 24.0, 3.0, 128.0), bool("caps", "Крышки", true),
        )
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.MODEL -> listOf(
            VfxField("model", "Модель", VfxFieldType.MODEL), float("scale", "Масштаб", 1.0, 0.0),
            text("animation", "Анимация"), bool("emissive", "Светится"),
        )
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.TRAIL -> listOf(
            int("length", "Точек", 24.0, 2.0, 256.0), float("width", "Ширина", 0.4, 0.0), int("sample_every", "Запись каждые N шагов", 1.0, 1.0, 10.0),
        )
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.BEAM -> listOf(
            vec("target", "Цель", 0f, 4f, 0f), float("width", "Ширина", 0.5, 0.0), int("segments", "Сегментов", 8.0, 1.0, 64.0),
        )
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SHAKE -> listOf(
            float("amplitude", "Амплитуда", 1.5, 0.0), float("frequency", "Частота", 14.0, 0.0), float("radius", "Радиус, бл.", 16.0, 0.5),
            bool("yaw", "Рыскание", true), bool("pitch", "Тангаж", true), bool("roll", "Крен", true),
        )
        else -> emptyList()
    }

    fun timeFields(kind: com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind): List<VfxField> {
        val scale = scalar("time_scale", "Масштаб ×", 1.0, 0.0, sources = EFFECT_SOURCES)
        val alpha = scalar("time_alpha", "Непрозрачность ×", 1.0, 0.0, 1.0, sources = EFFECT_SOURCES)
        return when (kind) {
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.EMITTER -> emptyList()
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.MODEL -> listOf(scale)
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SHAKE ->
                listOf(scalar("time_alpha", "Сила ×", 1.0, 0.0, sources = EFFECT_SOURCES))
            com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SCREEN ->
                listOf(scalar("time_alpha", "Сила ×", 1.0, 0.0, 1.0, sources = EFFECT_SOURCES))
            else -> listOf(scale, alpha)
        }
    }

    fun hasMaterial(kind: com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind): Boolean = when (kind) {
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.PLANE,
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CUBE,
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.SPHERE,
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.CYLINDER,
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.TRAIL,
        com.dimalab.storymodengine.client.vfx.definition.VfxObjectKind.BEAM -> true
        else -> false
    }

    fun rendererFields(type: String, renderer: com.google.gson.JsonObject): List<VfxField> {
        val fields = renderer(type)?.fields ?: return emptyList()
        if (type != "sprite") return fields
        var columns = 1
        var rows = 1
        val book = renderer.get("flipbook")
        if (book != null && book.isJsonArray && book.asJsonArray.size() == 2) {
            columns = book.asJsonArray[0].asInt
            rows = book.asJsonArray[1].asInt
        } else if (book != null && book.isJsonObject) {
            columns = VfxTree.number(book.asJsonObject, "columns", 1.0).toInt()
            rows = VfxTree.number(book.asJsonObject, "rows", 1.0).toInt()
        }
        columns = VfxTree.number(renderer, "columns", columns.toDouble()).toInt().coerceAtLeast(1)
        rows = VfxTree.number(renderer, "rows", rows.toDouble()).toInt().coerceAtLeast(1)
        return fields.map { field ->
            when (field.key) {
                "columns" -> VfxField(field.key, field.label, field.type, number = columns.toDouble(), min = field.min, max = field.max)
                "rows" -> VfxField(field.key, field.label, field.type, number = rows.toDouble(), min = field.min, max = field.max)
                "frames" -> VfxField(field.key, field.label, field.type, number = (columns * rows).toDouble(), min = field.min, max = (columns * rows).toDouble())
                else -> field
            }
        }
    }

    fun emitterFields(emitter: com.google.gson.JsonObject): List<VfxField> {
        val loop = VfxTree.bool(emitter, "loop", false)
        val cpu = VfxTree.string(emitter, "simulation", "auto") == "cpu"
        return emitterFields.filter { loop || (it.key != "loop_count" && it.key != "loop_delay") }.map { field ->
            when (field.key) {
                "duration" -> if (loop) VfxField(field.key, field.label, field.type, number = field.number, min = 0.05, max = field.max) else field
                "max" -> VfxField(field.key, field.label, field.type, number = field.number, min = 1.0, max = if (cpu) 20000.0 else 1000000.0)
                else -> field
            }
        }
    }

    fun module(type: String): VfxTypeSchema? = modules.firstOrNull { it.id == type }

    fun shape(type: String): VfxTypeSchema? = shapes.firstOrNull { it.id == type }

    fun renderer(type: String): VfxTypeSchema? = renderers.firstOrNull { it.id == type }

    fun moduleTitle(type: String): String = module(type)?.title ?: type

    fun categories(): List<String> = modules.map { it.category }.distinct()
}

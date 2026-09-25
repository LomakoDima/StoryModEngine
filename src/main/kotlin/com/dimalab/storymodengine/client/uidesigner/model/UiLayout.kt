package com.dimalab.storymodengine.client.uidesigner.model

enum class LayoutAnchor(val title: String, val fx: Float, val fy: Float) {
    TOP_LEFT("Слева сверху", 0f, 0f),
    TOP("Сверху", 0.5f, 0f),
    TOP_RIGHT("Справа сверху", 1f, 0f),
    LEFT("Слева", 0f, 0.5f),
    CENTER("Центр", 0.5f, 0.5f),
    RIGHT("Справа", 1f, 0.5f),
    BOTTOM_LEFT("Слева снизу", 0f, 1f),
    BOTTOM("Снизу", 0.5f, 1f),
    BOTTOM_RIGHT("Справа снизу", 1f, 1f),
}

enum class ElementType(val title: String, val icon: String) {
    PANEL("Панель", "objects"),
    IMAGE("Изображение", "texture"),
    TEXT("Текст", "font"),
    BUTTON("Кнопка", "select"),
}

enum class ElementLayer(val title: String) {
    BACKGROUND("Под виджетами"),
    FOREGROUND("Над виджетами"),
}

enum class ActionType(val title: String) {
    NONE("Нет"),
    OPEN_SCREEN("Открыть экран Minecraft"),
    OPEN_SME_SCREEN("Открыть экран SME"),
    CLOSE("Закрыть экран"),
    QUIT("Выйти"),
}

enum class EnterAnimation(val title: String) {
    NONE("Нет"),
    FADE("Проявление"),
    SLIDE_UP("Снизу вверх"),
    SLIDE_DOWN("Сверху вниз"),
    SLIDE_LEFT("Справа налево"),
    SLIDE_RIGHT("Слева направо"),
    SCALE("Масштаб"),
}

enum class LoopAnimation(val title: String) {
    NONE("Нет"),
    FLOAT("Парение"),
    PULSE("Пульс"),
    SPIN("Вращение"),
    SWAY("Покачивание"),
}

enum class ImageFit(val title: String) {
    STRETCH("Растянуть"),
    COVER("Заполнить"),
    TILE("Плитка"),
}

enum class TextAlign(val title: String) {
    LEFT("Слева"),
    CENTER("По центру"),
    RIGHT("Справа"),
}

enum class SkinType(val title: String) {
    FLAT("Плоская"),
    TEXTURE("Текстура"),
}

class ButtonSkin {
    var type: SkinType = SkinType.FLAT
    var fill: Int = 0xE0202630.toInt()
    var hoverFill: Int = 0xF03A4250.toInt()
    var border: Int = 0xFF5B9BF0.toInt()
    var borderWidth: Float = 1f
    var radius: Float = 4f
    var textColor: Int = 0xFFFFFFFF.toInt()
    var hoverTextColor: Int = 0xFFFFE08A.toInt()
    var texture: String = ""
    var hoverTexture: String = ""
    var slice: Int = 4

    fun copy(): ButtonSkin = ButtonSkin().also {
        it.type = type
        it.fill = fill
        it.hoverFill = hoverFill
        it.border = border
        it.borderWidth = borderWidth
        it.radius = radius
        it.textColor = textColor
        it.hoverTextColor = hoverTextColor
        it.texture = texture
        it.hoverTexture = hoverTexture
        it.slice = slice
    }
}

class WidgetOverride {
    var dx: Int = 0
    var dy: Int = 0
    var width: Int? = null
    var height: Int? = null
    var hidden: Boolean = false
    var label: String? = null
    var alpha: Float = 1f
    var skin: ButtonSkin? = null

    fun isEmpty(): Boolean = dx == 0 && dy == 0 && width == null && height == null && !hidden && label == null && alpha >= 1f && skin == null
}

class HudOverride {
    var dx: Float = 0f
    var dy: Float = 0f
    var scale: Float = 1f
    var alpha: Float = 1f
    var hidden: Boolean = false

    fun isEmpty(): Boolean = dx == 0f && dy == 0f && scale == 1f && alpha >= 1f && !hidden
}

class BackgroundStyle {
    var enabled: Boolean = false
    var color: Int = 0xFF101820.toInt()
    var gradient: Int? = 0xFF2A1840.toInt()
    var image: String = ""
    var fit: ImageFit = ImageFit.COVER
    var dim: Float = 0f
}

class LayoutElement {
    var id: String = ""
    var name: String = ""
    var type: ElementType = ElementType.PANEL
    var layer: ElementLayer = ElementLayer.FOREGROUND
    var anchor: LayoutAnchor = LayoutAnchor.CENTER
    var x: Float = 0f
    var y: Float = 0f
    var width: Float = 100f
    var height: Float = 40f
    var hidden: Boolean = false
    var fill: Int = 0xC0101418.toInt()
    var gradient: Int? = null
    var gradientAngle: Float = 90f
    var radius: Float = 6f
    var border: Int = 0x805B9BF0.toInt()
    var borderWidth: Float = 0f
    var opacity: Float = 1f
    var text: String = ""
    var textColor: Int = 0xFFFFFFFF.toInt()
    var fontSize: Float = 9f
    var font: String = ""
    var align: TextAlign = TextAlign.CENTER
    var image: String = ""
    var imageFit: ImageFit = ImageFit.COVER
    var tint: Int = 0xFFFFFFFF.toInt()
    var action: ActionType = ActionType.NONE
    var actionTarget: String = ""
    var hoverScale: Float = 1.04f
    var hoverFill: Int = 0xF03A4250.toInt()
    var enter: EnterAnimation = EnterAnimation.NONE
    var enterDelay: Int = 0
    var enterDuration: Int = 400
    var loop: LoopAnimation = LoopAnimation.NONE
    var loopSpeed: Float = 1f
}

class UiLayout {
    var target: String = ""
    var widgets: MutableMap<String, WidgetOverride> = LinkedHashMap()
    var hud: MutableMap<String, HudOverride> = LinkedHashMap()
    var background: BackgroundStyle = BackgroundStyle()
    var hideLogo: Boolean = false
    var logo: String = ""
    var hideSplash: Boolean = false
    var hidePanoramaOverlay: Boolean = false
    var buttonSkin: ButtonSkin? = null
    var elements: MutableList<LayoutElement> = ArrayList()

    fun widget(key: String): WidgetOverride = widgets.getOrPut(key) { WidgetOverride() }

    fun hudOverride(id: String): HudOverride = hud.getOrPut(id) { HudOverride() }

    fun normalize() {
        if (widgets == null) widgets = LinkedHashMap()
        if (hud == null) hud = LinkedHashMap()
        if (elements == null) elements = ArrayList()
        if (background == null) background = BackgroundStyle()
        widgets.entries.removeIf { it.value.isEmpty() }
        hud.entries.removeIf { it.value.isEmpty() }
    }
}

package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Checkbox
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.Dropdown
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.NumberField
import com.dimalab.storymodengine.client.ui.RichText
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.TextField
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiContent
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiTheme
import com.dimalab.storymodengine.client.ui.UiThemeProvider
import com.dimalab.storymodengine.client.ui.UiTypewriter
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.backgroundGradient
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontFamily
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.rotate
import com.dimalab.storymodengine.client.ui.scale
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textGlow
import com.dimalab.storymodengine.client.ui.textOutline
import com.dimalab.storymodengine.client.ui.textShadow
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import kotlinx.coroutines.isActive
import kotlin.math.sin

@UiScreen("font_test")
fun defineFontTest(): UiScreenDefinition = UiScreenDefinition(
    id = "font_test",
    closeOnEscape = true,
    content = {
        val colors = LocalUiTheme.current.colors
        val typewriter = remember { UiTypewriter(charactersPerSecond = 28f).also { it.start(TYPEWRITER) } }
        var name by remember { mutableStateOf("Гладкий текст в поле") }
        var notes by remember { mutableStateOf("Многострочное поле тоже рисуется шрифтом Noto Sans: каретка, выделение и перенос по его метрикам.") }
        var amount by remember { mutableStateOf(42.5) }
        var checked by remember { mutableStateOf(true) }
        var pick by remember { mutableStateOf<String?>("Второй") }
        var animatedSize by remember { mutableStateOf(18f) }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (isActive) {
                val seconds = (withFrameNanos { it } - start) / 1_000_000_000.0
                animatedSize = (26.0 + 16.0 * sin(seconds * 1.3)).toFloat()
            }
        }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .size(UiLength.Px(470f), UiLength.Percent(94f))
                    .scrollable()
                    .background(0xF01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(10f)
                    .foreground(colors.text),
            ) {
                section("Sizes: vanilla, then Noto Sans") {
                    Text(SAMPLE, modifier = Modifier.fontFamily(com.dimalab.storymodengine.client.ui.text.font.UiFonts.VANILLA_ID))
                    for (size in listOf(9f, 12f, 18f, 36f, 64f)) {
                        Text(if (size >= 36f) "Шрифт $size" else "$SAMPLE ($size)", modifier = Modifier.fontFamily(NOTO).fontSize(size).textWrap(false))
                    }
                }
                section("Bold and italic (synthesised)") {
                    Row(modifier = Modifier.gap(14f).fontFamily(NOTO).fontSize(14f)) {
                        Text("Обычный")
                        Text("Жирный", modifier = Modifier.fontStyle(bold = true))
                        Text("Курсив", modifier = Modifier.fontStyle(italic = true))
                        Text("Жирный курсив", modifier = Modifier.fontStyle(bold = true, italic = true))
                    }
                }
                section("Outline, glow, soft shadow") {
                    Row(
                        modifier = Modifier
                            .gap(16f)
                            .padding(10f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .backgroundGradient(0xFF3A6EA5.toInt(), 0xFF7A4FA0.toInt(), 0f)
                            .borderRadius(6f)
                            .fontFamily(NOTO)
                            .fontSize(22f),
                    ) {
                        Text("Обводка", modifier = Modifier.textOutline(1.2f, 0xFF000000.toInt()).foreground(0xFFFFD27A.toInt()))
                        Text("Свечение", modifier = Modifier.textGlow(3f, 0xFF7FE0FF.toInt()).foreground(0xFFFFFFFF.toInt()))
                        Text("Тень", modifier = Modifier.textShadow(2f, 2f, 0xC0000000.toInt(), softness = 2f))
                        Text(
                            "Всё",
                            modifier = Modifier
                                .foreground(0xFFFFFFFF.toInt())
                                .textOutline(1f, 0xFF20103A.toInt())
                                .textGlow(3f, 0xFFFF66CC.toInt())
                                .textShadow(2f, 3f, 0xA0000000.toInt(), softness = 1.5f),
                        )
                    }
                    Text("Пиксельный шрифт: только жёсткая тень", modifier = Modifier.textShadow(1f, 1f, 0xFF000000.toInt()).textOutline(1f, 0xFFFF0000.toInt()))
                }
                section("Animated size and a transformed card") {
                    Row(modifier = Modifier.gap(20f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Box(modifier = Modifier.size(UiLength.Px(170f), UiLength.Px(50f))) {
                            Text("Размер", modifier = Modifier.align(UiAlign.START, UiAlign.CENTER).fontFamily(NOTO).fontSize(animatedSize).textWrap(false))
                        }
                        Box(
                            modifier = Modifier
                                .padding(8f)
                                .rotate(-12f)
                                .scale(1.6f)
                                .background(colors.surfaceRaised)
                                .borderRadius(4f)
                                .fontFamily(NOTO),
                        ) {
                            Text("Поворот и масштаб")
                        }
                    }
                }
                section("Fonts mixed in formatted text, with a typewriter") {
                    RichText(
                        "Пиксельный текст, <font=storymodengine:noto_sans>гладкий <b>жирный</b> <i>курсив</i> " +
                            "<outline=#000 width=1><color=gold>с обводкой</color></outline> <glow=#5B9BF0 radius=3>со свечением</glow> " +
                            "<shadow=#000 x=1 y=1 softness=1>с тенью</shadow> <wave>волной</wave> <glitch>сбой</glitch></font> " +
                            "и снова пиксели <item=minecraft:diamond> — на одной базовой линии. <u>Подчёркнуто</u> и " +
                            "<font=storymodengine:noto_sans><u>подчёркнуто</u> <s>зачёркнуто</s></font>.",
                    )
                    Box(modifier = Modifier.width(UiLength.Px(440f)).padding(6f).background(0x40000000).borderRadius(4f).fontFamily(NOTO).fontSize(12f)) {
                        RichText(typewriter.document, typewriter)
                    }
                    Button("Заново", { typewriter.start(TYPEWRITER) })
                }
                section("Text fields in Noto Sans") {
                    Column(modifier = Modifier.gap(6f).fontFamily(NOTO)) {
                        Row(modifier = Modifier.gap(8f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            TextField(name, { name = it }, modifier = Modifier.width(UiLength.Px(180f)))
                            NumberField(amount, { amount = it }, min = 0.0, max = 100.0, step = 0.5, decimals = 1)
                        }
                        TextField(notes, { notes = it }, singleLine = false, maxLines = 4, modifier = Modifier.width(UiLength.Px(260f)).fontSize(11f))
                    }
                }
                section("Outside the prebaked characters (appear a moment later)") {
                    Text("Ελληνικά · ♥ € № ½ ∞ ★ ✓ · ÆØÅ ß œ", modifier = Modifier.fontFamily(NOTO).fontSize(16f))
                }
                section("A theme with a font") {
                    UiThemeProvider(UiTheme.Dark.copy(fontFamily = NOTO)) {
                        Row(modifier = Modifier.gap(10f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                            Button("Кнопка", {}, variant = UiButtonVariant.PRIMARY)
                            Checkbox(checked, { checked = it }, label = "Флажок")
                            Dropdown(listOf("Первый", "Второй", "Третий"), pick, { pick = it })
                        }
                    }
                }
            }
        }
    },
)

private const val NOTO = "storymodengine:noto_sans"
private const val SAMPLE = "Съешь же ещё этих мягких французских булок — The quick brown fox 0123"
private const val TYPEWRITER =
    "Гладкие буквы проявляются так же, как пиксельные: <pause=8>плавно, <speed=0.5>с паузами…</speed> " +
        "и с <b>любой</b> <color=#FFAA00>разметкой</color>."

@Composable
private fun section(title: String, content: UiContent) {
    Column(modifier = Modifier.gap(4f)) {
        Text(title, modifier = Modifier.fontStyle(bold = true).foreground(0xFF9AA4B2.toInt()))
        content()
    }
}

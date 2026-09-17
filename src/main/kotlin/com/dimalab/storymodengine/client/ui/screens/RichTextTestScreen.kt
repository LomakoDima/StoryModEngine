package com.dimalab.storymodengine.client.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.api.ui.annotation.UiScreen
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.RichText
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiContent
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiScreenDefinition
import com.dimalab.storymodengine.client.ui.UiTypewriter
import com.dimalab.storymodengine.client.ui.align
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontSize
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.scrollable
import com.dimalab.storymodengine.client.ui.size
import com.dimalab.storymodengine.client.ui.textAlign
import com.dimalab.storymodengine.client.ui.width

@UiScreen("richtext_test")
fun defineRichTextTest(): UiScreenDefinition = UiScreenDefinition(
    id = "richtext_test",
    closeOnEscape = true,
    content = {
        val colors = LocalUiTheme.current.colors
        val typewriter = remember { UiTypewriter(charactersPerSecond = 30f).also { it.start(TYPEWRITER_TEXT) } }

        Box(modifier = Modifier.size(UiLength.Percent(100f), UiLength.Percent(100f))) {
            Column(
                modifier = Modifier
                    .align(UiAlign.CENTER, UiAlign.CENTER)
                    .size(UiLength.Px(420f), UiLength.Percent(92f))
                    .scrollable()
                    .background(0xE01B2028.toInt())
                    .border(1f, 0xFF5A6474.toInt(), radius = 8f)
                    .padding(10f)
                    .gap(8f)
                    .foreground(colors.text),
            ) {
                section("Styles") {
                    RichText("<b>Жирный</b>, <i>курсив</i>, <u>подчёркнутый</u>, <s>зачёркнутый</s>, <glitch>сбой</glitch>.")
                    RichText("Вложенность: <b>очень <i><color=gold>жирный</color></i></b> и <color=#5CF>#5CF</color>, <color=#80FF5555>полупрозрачный</color>.")
                }
                section("Effects") {
                    RichText("<shake>Тряска</shake>  <wave>волна по буквам</wave>  <shake amplitude=0.5 speed=20>дрожь</shake>")
                    RichText("<rainbow>Радуга переливается</rainbow>  <gradient=#FF5555:#5555FF>градиент от красного</gradient>  <gradient=gold:aqua speed=1>бегущий</gradient>")
                    RichText("<pulse>Пульс прозрачности</pulse>  <wave amplitude=1 speed=6><rainbow speed=1>всё сразу</rainbow></wave>")
                }
                section("Icons and wrapping") {
                    Box(modifier = Modifier.width(UiLength.Px(170f)).padding(4f).background(0x40000000).borderRadius(4f)) {
                        RichText("Принеси мне <item=minecraft:diamond> <color=aqua><b>алмаз</b></color>, <item=minecraft:iron_ingot count=3> три слитка и <item=minecraft:bread> хлеб — перенос строки держит иконки на месте.")
                    }
                    RichText("По центру с иконкой <item=minecraft:emerald> изумруда.", modifier = Modifier.width(UiLength.Px(400f)).textAlign(UiAlign.CENTER))
                    RichText("<b>Крупно</b> <item=minecraft:golden_apple> <wave>и волной</wave>", modifier = Modifier.fontSize(18f))
                }
                section("Broken markup (shown literally)") {
                    RichText("<colr=red>опечатка</colr>, <wave speed=fast>не число</wave>, </b> лишний, <item> без id, а 2 < 3 — просто текст.")
                }
                section("Typewriter") {
                    Box(modifier = Modifier.width(UiLength.Px(400f)).padding(6f).background(0x40000000).borderRadius(4f)) {
                        RichText(typewriter.document, typewriter)
                    }
                    Row(modifier = Modifier.gap(6f).alignItems(UiAlign.START, UiAlign.CENTER)) {
                        Button("Заново", { typewriter.start(TYPEWRITER_TEXT) })
                        Button("Показать всё", { typewriter.skip() })
                        Text(if (typewriter.isComplete) "готово" else "печатает… ${typewriter.revealed}", modifier = Modifier.foreground(colors.textMuted))
                    }
                }
            }
        }
    },
)

private const val TYPEWRITER_TEXT =
    "Стой, путник. Слушай внимательно, <pause=10>я скажу это один раз. " +
        "<speed=0.4>Медленно и весомо…</speed> а потом снова быстро! " +
        "Держи <item=minecraft:compass> компас <color=gold>и не <shake>оглядывайся</shake></color>."

@Composable
private fun section(title: String, content: UiContent) {
    Column(modifier = Modifier.gap(4f)) {
        Text(title, modifier = Modifier.fontStyle(bold = true).foreground(0xFF9AA4B2.toInt()))
        content()
    }
}

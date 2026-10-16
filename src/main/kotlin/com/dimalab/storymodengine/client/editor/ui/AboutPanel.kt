package com.dimalab.storymodengine.client.editor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dimalab.storymodengine.client.editor.assetedit.InfoGrid
import com.dimalab.storymodengine.client.gpu.SmeGpuCaps
import com.dimalab.storymodengine.client.model.IrisCompat
import com.dimalab.storymodengine.client.ui.Box
import com.dimalab.storymodengine.client.ui.Button
import com.dimalab.storymodengine.client.ui.Column
import com.dimalab.storymodengine.client.ui.FlowRow
import com.dimalab.storymodengine.client.ui.Icon
import com.dimalab.storymodengine.client.ui.LocalUiTheme
import com.dimalab.storymodengine.client.ui.Modifier
import com.dimalab.storymodengine.client.ui.Row
import com.dimalab.storymodengine.client.ui.Text
import com.dimalab.storymodengine.client.ui.UiAlign
import com.dimalab.storymodengine.client.ui.UiButtonVariant
import com.dimalab.storymodengine.client.ui.UiLength
import com.dimalab.storymodengine.client.ui.UiSpacing
import com.dimalab.storymodengine.client.ui.UiTextRole
import com.dimalab.storymodengine.client.ui.alignItems
import com.dimalab.storymodengine.client.ui.background
import com.dimalab.storymodengine.client.ui.border
import com.dimalab.storymodengine.client.ui.borderRadius
import com.dimalab.storymodengine.client.ui.fontStyle
import com.dimalab.storymodengine.client.ui.foreground
import com.dimalab.storymodengine.client.ui.gap
import com.dimalab.storymodengine.client.ui.grow
import com.dimalab.storymodengine.client.ui.padding
import com.dimalab.storymodengine.client.ui.textStyle
import com.dimalab.storymodengine.client.ui.textWrap
import com.dimalab.storymodengine.client.ui.width
import com.dimalab.storymodengine.client.ui.withAlpha
import net.minecraft.SharedConstants
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.ModList
import net.minecraftforge.fml.loading.FMLEnvironment
import net.minecraftforge.versions.forge.ForgeVersion

private const val BRAND = 0xFFE8792B.toInt()

private class AboutInfo(
    val version: String,
    val authors: String,
    val license: String,
    val environment: List<Pair<String, String>>,
)

private val SUBSYSTEMS = listOf(
    "flow" to "Flow",
    "quest" to "Квесты",
    "dialogue" to "Диалоги",
    "cutscene" to "Катсцены",
    "trigger" to "Триггеры",
    "npc" to "NPC",
    "model" to "Модели glTF",
    "vfx" to "VFX",
    "script" to "Сценарии .sme",
)

private fun collectInfo(): AboutInfo {
    val container = ModList.get().getModContainerById("storymodengine").orElse(null)
    val info = container?.modInfo
    val version = info?.version?.toString() ?: "?"
    val authors = info?.config?.getConfigElement<String>("authors")?.orElse(null) ?: ""
    val license = info?.owningFile?.license ?: ""
    val kotlin = ModList.get().getModContainerById("kotlinforforge").map { it.modInfo.version.toString() }.orElse(null)
    val java = System.getProperty("java.version").orEmpty()
    val vendor = System.getProperty("java.vendor").orEmpty()
    val environment = buildList {
        add("Minecraft" to SharedConstants.getCurrentVersion().name)
        add("Forge" to ForgeVersion.getVersion())
        if (kotlin != null) add("Kotlin for Forge" to kotlin)
        add("Java" to if (vendor.isEmpty()) java else "$java · $vendor")
        add("Сборка" to if (FMLEnvironment.production) "релизный jar" else "dev-окружение")
        add("OpenGL" to "${SmeGpuCaps.glVersion()} · ${SmeGpuCaps.renderer()}")
        add("GPU-уровень" to (SmeGpuCaps.tier().name + (SmeGpuCaps.computeUnavailableReason()?.let { " — $it" } ?: "")))
        add("Шейдерпак" to if (IrisCompat.isShaderPackActive()) "активен" else if (IrisCompat.isLoaded()) "Oculus/Iris, выключен" else "нет")
    }
    return AboutInfo(version, authors, license, environment)
}

private fun report(info: AboutInfo): String = buildString {
    append("StoryModEngine ").append(info.version).append('\n')
    for ((label, value) in info.environment) append(label).append(": ").append(value).append('\n')
}

@Composable
fun AboutPanel() {
    val colors = LocalUiTheme.current.colors
    val info = remember { collectInfo() }
    Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.MD)) {
        Row(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.SM).alignItems(UiAlign.START, UiAlign.CENTER)) {
            Box(modifier = Modifier.padding(7f, 3f).borderRadius(4f).background(BRAND)) {
                Text("SME", modifier = Modifier.textWrap(false).textStyle(UiTextRole.SUBTITLE).fontStyle(bold = true).foreground(0xFFFFFFFF.toInt()))
            }
            Column(modifier = Modifier.grow(1f).gap(1f)) {
                Text("StoryModEngine", modifier = Modifier.textWrap(false).textStyle(UiTextRole.SUBTITLE).fontStyle(bold = true).foreground(colors.text))
                Text(
                    listOf("версия ${info.version}", info.authors, info.license.takeIf { it.isNotBlank() }?.let { "лицензия $it" })
                        .filter { !it.isNullOrBlank() }.joinToString(" · "),
                    modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.textMuted),
                )
            }
        }

        Text(
            "Движок геймплея и сюжета для Forge — слой, на котором строятся другие моды. Квесты, диалоги, катсцены и триггеры " +
                "описываются декларативно и компилируются в единый граф исполнения Flow; сеть, capabilities и ресурсы движок берёт на себя.",
            modifier = Modifier.width(UiLength.Percent(100f)).textStyle(UiTextRole.BODY, colors.textMuted),
        )

        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
            SectionTitle("Подсистемы")
            FlowRow(modifier = Modifier.width(UiLength.Percent(100f)).gap(4f)) {
                for ((icon, label) in SUBSYSTEMS) {
                    Row(
                        modifier = Modifier
                            .padding(6f, 3f)
                            .gap(4f)
                            .alignItems(UiAlign.START, UiAlign.CENTER)
                            .borderRadius(3f)
                            .background(colors.surfaceSunken)
                            .border(1f, withAlpha(colors.border, 0x70), 3f),
                    ) {
                        Icon(icon, 9f, colors.textMuted)
                        Text(label, modifier = Modifier.textWrap(false).textStyle(UiTextRole.CAPTION, colors.text))
                    }
                }
            }
        }

        Column(modifier = Modifier.width(UiLength.Percent(100f)).gap(UiSpacing.XS)) {
            Row(modifier = Modifier.width(UiLength.Percent(100f)).alignItems(UiAlign.START, UiAlign.CENTER)) {
                Box(modifier = Modifier.grow(1f)) { SectionTitle("Окружение") }
                Button(
                    "Копировать",
                    onClick = {
                        Minecraft.getInstance().keyboardHandler.clipboard = report(info)
                        EditorNotifications.success("Скопировано", "Сведения об окружении — в буфере обмена")
                    },
                    variant = UiButtonVariant.GHOST,
                    icon = "copy",
                )
            }
            Box(
                modifier = Modifier
                    .width(UiLength.Percent(100f))
                    .padding(6f, 5f)
                    .borderRadius(3f)
                    .background(colors.surfaceSunken),
            ) {
                InfoGrid(info.environment, labelWidth = 104f)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    val colors = LocalUiTheme.current.colors
    Text(text, modifier = Modifier.textWrap(false).textStyle(UiTextRole.BODY).fontStyle(bold = true).foreground(colors.text))
}

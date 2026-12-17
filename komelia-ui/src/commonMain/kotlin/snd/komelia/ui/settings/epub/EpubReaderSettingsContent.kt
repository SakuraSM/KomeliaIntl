package snd.komelia.ui.settings.epub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reading_text_settings_help
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reading_advanced
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_epub_page_turn_animation
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reader_epub_volume_keys
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_immersive
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_immersive_desc
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_reader_type
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_reader_type_komga_desc
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_reader_type_ttsu_desc
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_reader_type_ttsu_github
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_spacing_value
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_top_spacing
import org.jetbrains.compose.resources.stringResource
import snd.komelia.settings.model.EpubDisplaySettings
import snd.komelia.settings.model.EpubReaderType
import snd.komelia.settings.model.EpubReaderType.KOMGA_EPUB
import snd.komelia.settings.model.EpubReaderType.TTSU_EPUB
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.common.components.DropdownChoiceMenu
import snd.komelia.ui.common.components.LabeledEntry
import snd.komelia.ui.common.components.SettingsSection
import snd.komelia.ui.common.components.SwitchWithLabel
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.cursorForHand
import snd.komelia.ui.strings.AppStrings
import snd.komelia.ui.strings.stringLabels

@Composable
fun EpubReaderSettingsContent(
    readerType: EpubReaderType,
    onReaderChange: (EpubReaderType) -> Unit,
    displaySettings: EpubDisplaySettings,
    onDisplaySettingsChange: (EpubDisplaySettings) -> Unit,
    immersionContent: @Composable () -> Unit = {},
) {
    SettingsSection {
        Text(stringResource(Res.string.reading_text_settings_help))
        if (LocalPlatform.current == PlatformType.MOBILE) {
            SwitchWithLabel(
                checked = displaySettings.immersiveMode,
                onCheckedChange = { onDisplaySettingsChange(displaySettings.copy(immersiveMode = it)) },
                label = { Text(stringResource(Res.string.settings_epub_immersive)) },
                supportingText = { Text(stringResource(Res.string.settings_epub_immersive_desc)) },
            )
            SwitchWithLabel(
                checked = displaySettings.volumeKeysNavigation,
                onCheckedChange = { onDisplaySettingsChange(displaySettings.copy(volumeKeysNavigation = it)) },
                label = { Text(stringResource(Res.string.reader_epub_volume_keys)) },
            )
        }
        SwitchWithLabel(
            checked = displaySettings.pageTurnAnimation,
            onCheckedChange = { onDisplaySettingsChange(displaySettings.copy(pageTurnAnimation = it)) },
            label = { Text(stringResource(Res.string.reader_epub_page_turn_animation)) },
        )
        immersionContent()

        var advanced by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { advanced = !advanced }) { Text(stringResource(Res.string.reading_advanced)) }
        if (advanced) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownChoiceMenu(
                selectedOption = LabeledEntry(
                    readerType,
                    stringResource(AppStrings.forEpubReaderType(readerType))
                ),
                options = stringLabels(EpubReaderType.entries) { AppStrings.forEpubReaderType(it) },
                onOptionChange = { onReaderChange(it.value) },
                label = { Text(stringResource(Res.string.settings_epub_reader_type)) },
                inputFieldModifier = Modifier.fillMaxWidth().animateContentSize(),
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(readerType == TTSU_EPUB) {
                val uriHandler = LocalUriHandler.current
                ElevatedButton(
                    onClick = { uriHandler.openUri("https://github.com/ttu-ttu/ebook-reader") },
                    modifier = Modifier.cursorForHand()
                ) {
                    Text(stringResource(Res.string.settings_epub_reader_type_ttsu_github))
                }
            }
        }

            DropdownChoiceMenu(
                selectedOption = LabeledEntry(displaySettings.topSpacingDp, stringResource(Res.string.settings_epub_spacing_value, displaySettings.topSpacingDp)),
                options = listOf(0, 8, 16, 24, 32, 48).map { LabeledEntry(it, stringResource(Res.string.settings_epub_spacing_value, it)) },
                onOptionChange = { onDisplaySettingsChange(displaySettings.copy(extraTopSpacingDp = it.value)) },
                label = { Text(stringResource(Res.string.settings_epub_top_spacing)) },
                inputFieldModifier = Modifier.fillMaxWidth(),
            )
        when (readerType) {
            TTSU_EPUB -> Text(stringResource(Res.string.settings_epub_reader_type_ttsu_desc))
            KOMGA_EPUB -> Text(stringResource(Res.string.settings_epub_reader_type_komga_desc))
        }
        }
    }
}

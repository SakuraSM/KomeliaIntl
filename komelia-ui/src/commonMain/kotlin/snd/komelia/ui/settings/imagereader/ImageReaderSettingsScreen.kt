package snd.komelia.ui.settings.imagereader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import snd.komelia.ui.common.components.SettingsSection
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_image_title
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.LocalWindowState
import snd.komelia.ui.reader.ReaderImmersionControls
import snd.komelia.ui.settings.SettingsScreenContainer

class ImageReaderSettingsScreen : Screen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val windowState = LocalWindowState.current
        val vm = rememberScreenModel { viewModelFactory.getImageReaderSettingsViewModel() }
        LaunchedEffect(Unit) { vm.initialize() }
        val scope = rememberCoroutineScope()

        SettingsScreenContainer(stringResource(Res.string.settings_image_title)) {
            ImageReaderSettingsContent(
                loadThumbnailPreviews = vm.loadThumbnailsPreview.collectAsState().value,
                onLoadThumbnailPreviewsChange = vm::onLoadThumbnailsPreviewChange,
                volumeKeysNavigation = vm.volumeKeysNavigation.collectAsState().value,
                onVolumeKeysNavigationChange = vm::onVolumeKeysNavigationChange,
                readerModeHintsEnabled = vm.readerModeHintsEnabled.collectAsState().value,
                isSavingReaderModeHints = vm.isSavingReaderModeHints.collectAsState().value,
                onReaderModeHintsChange = vm::onReaderModeHintsChange,

                onCacheClear = vm::onClearImageCache,
                onnxRuntimeSettingsState = vm.onnxRuntimeSettingsState,
                advancedContent = { SettingsSection { DefaultColorCorrectionSettings(vm.defaultColorCorrection) {
                    scope.launch { vm.defaultColorCorrection.initialize() }
                } } },
                immersionContent = {
                    SettingsSection {
                        ReaderImmersionControls(
                            windowState = windowState,
                            keepScreenOn = vm.readerKeepScreenOn.collectAsState().value,
                            onKeepScreenOnChange = vm::onReaderKeepScreenOnChange,
                            screenBrightness = vm.readerScreenBrightness.collectAsState().value,
                            onScreenBrightnessChange = vm::onReaderScreenBrightnessChange,
                            statusBarEnabled = vm.readerStatusBarEnabled.collectAsState().value,
                            onStatusBarEnabledChange = vm::onReaderStatusBarEnabledChange,
                        )
                    }
                },
            )
        }
    }
}

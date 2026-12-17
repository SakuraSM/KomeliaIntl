package snd.komelia.ui.settings.epub

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_epub_title
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.LoadState
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.LocalWindowState
import snd.komelia.ui.common.components.ErrorContent
import snd.komelia.ui.common.components.LoadingMaxSizeIndicator
import snd.komelia.ui.reader.ReaderImmersionControls
import snd.komelia.ui.settings.SettingsScreenContainer

class EpubReaderSettingsScreen : Screen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val windowState = LocalWindowState.current
        val vm = rememberScreenModel { viewModelFactory.getEpubReaderSettingsViewModel() }
        LaunchedEffect(Unit) {
            vm.initialize()
        }
        SettingsScreenContainer(title = stringResource(Res.string.settings_epub_title)) {
            when (val result = vm.state.collectAsState().value) {
                is LoadState.Error -> ErrorContent(result.exception)
                LoadState.Uninitialized, LoadState.Loading -> LoadingMaxSizeIndicator()
                is LoadState.Success<Unit> -> EpubReaderSettingsContent(
                    vm.selectedEpubReader.collectAsState().value,
                    vm::onSelectedTypeChange,
                    vm.displaySettings.collectAsState().value,
                    vm::onDisplaySettingsChange,
                    immersionContent = {
                        ReaderImmersionControls(
                            windowState = windowState,
                            keepScreenOn = vm.readerKeepScreenOn.collectAsState().value,
                            onKeepScreenOnChange = vm::onReaderKeepScreenOnChange,
                            screenBrightness = vm.readerScreenBrightness.collectAsState().value,
                            onScreenBrightnessChange = vm::onReaderScreenBrightnessChange,
                            statusBarEnabled = vm.readerStatusBarEnabled.collectAsState().value,
                            onStatusBarEnabledChange = vm::onReaderStatusBarEnabledChange,
                        )
                    },
                )
            }

        }
    }
}
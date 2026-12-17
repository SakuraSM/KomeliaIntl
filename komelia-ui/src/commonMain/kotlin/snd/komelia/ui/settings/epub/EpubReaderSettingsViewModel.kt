package snd.komelia.ui.settings.epub

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.EpubReaderSettingsRepository
import snd.komelia.settings.model.EpubDisplaySettings
import snd.komelia.settings.model.EpubReaderType
import snd.komelia.settings.model.EpubReaderType.TTSU_EPUB
import snd.komelia.ui.LoadState

class EpubReaderSettingsViewModel(
    private val settingsRepository: EpubReaderSettingsRepository,
    private val commonSettingsRepository: CommonSettingsRepository? = null,
) : StateScreenModel<LoadState<Unit>>(LoadState.Uninitialized) {
    val displaySettings = MutableStateFlow(EpubDisplaySettings())
    val selectedEpubReader = MutableStateFlow(TTSU_EPUB)
    val readerKeepScreenOn = MutableStateFlow(false)
    val readerScreenBrightness = MutableStateFlow<Float?>(null)
    val readerStatusBarEnabled = MutableStateFlow(true)

    suspend fun initialize() {
        if (state.value !is LoadState.Uninitialized) return
        displaySettings.value = settingsRepository.getDisplaySettings().first()
        selectedEpubReader.value = settingsRepository.getReaderType().first()
        commonSettingsRepository?.let { common ->
            readerKeepScreenOn.value = common.getReaderKeepScreenOn().first()
            readerScreenBrightness.value = common.getReaderScreenBrightness().first()
            readerStatusBarEnabled.value = common.getReaderStatusBarEnabled().first()
        }
        mutableState.value = LoadState.Success(Unit)
    }

    fun onDisplaySettingsChange(settings: EpubDisplaySettings) {
        displaySettings.value = settings
        screenModelScope.launch { settingsRepository.putDisplaySettings(settings) }
    }

    fun onSelectedTypeChange(type: EpubReaderType) {
        selectedEpubReader.value = type
        screenModelScope.launch { settingsRepository.putReaderType(type) }
    }

    fun onReaderKeepScreenOnChange(enabled: Boolean) {
        readerKeepScreenOn.value = enabled
        commonSettingsRepository?.let { common ->
            screenModelScope.launch { common.putReaderKeepScreenOn(enabled) }
        }
    }

    fun onReaderScreenBrightnessChange(brightness: Float?) {
        val clamped = brightness?.coerceIn(0.02f, 1.0f)
        readerScreenBrightness.value = clamped
        commonSettingsRepository?.let { common ->
            screenModelScope.launch { common.putReaderScreenBrightness(clamped) }
        }
    }

    fun onReaderStatusBarEnabledChange(enabled: Boolean) {
        readerStatusBarEnabled.value = enabled
        commonSettingsRepository?.let { common ->
            screenModelScope.launch { common.putReaderStatusBarEnabled(enabled) }
        }
    }
}

package snd.komelia.ui.settings.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.ServerConnectionStatus
import snd.komelia.settings.ServerUrlResolution
import snd.komelia.settings.ServerUrlResolver
import snd.komelia.ui.common.ServerUrlValidationError
import snd.komelia.ui.common.validateServerUrl

private const val PROBE_RESULT_WAIT_MILLIS = 10_000L

class NetworkSettingsViewModel(
    private val settingsRepository: CommonSettingsRepository,
    val serverUrlResolver: ServerUrlResolver,
) : ScreenModel {
    var lanServerUrl by mutableStateOf("")
        private set
    var appliedLanServerUrl by mutableStateOf("")
        private set
    var lanAutoSwitchEnabled by mutableStateOf(false)
        private set
    var lanServerUrlError by mutableStateOf<ServerUrlValidationError?>(null)
        private set
    var isWorking by mutableStateOf(false)
        private set
    var saveFailed by mutableStateOf(false)
        private set
    private var initialized = false

    fun initialize() {
        if (initialized || isWorking) return
        launchAction {
            appliedLanServerUrl = settingsRepository.getLanServerUrl().first()
            lanServerUrl = appliedLanServerUrl
            lanAutoSwitchEnabled = settingsRepository.getLanAutoSwitchEnabled().first()
            lanServerUrlError = validateOptionalLanUrl(lanServerUrl)
            initialized = true
        }
    }

    fun onLanServerUrlChange(url: String) {
        if (isWorking) return
        lanServerUrl = url
        lanServerUrlError = validateOptionalLanUrl(url)
        saveFailed = false
    }

    fun onLanAutoSwitchEnabledChange(enabled: Boolean) {
        if (!initialized || probeBusy() || enabled == lanAutoSwitchEnabled) return
        launchAction {
            val previousGeneration = serverUrlResolver.resolution.value.generation
            settingsRepository.putLanAutoSwitchEnabled(enabled)
            lanAutoSwitchEnabled = enabled
            if (enabled && appliedLanServerUrl.isNotBlank()) awaitProbe(previousGeneration)
        }
    }

    fun checkLanConnection() {
        if (!initialized || probeBusy()) return
        val url = lanServerUrl.trim()
        lanServerUrlError = validateOptionalLanUrl(url)
        if (lanServerUrlError != null) return
        val addressChanged = url != appliedLanServerUrl
        val shouldProbe = lanAutoSwitchEnabled && url.isNotBlank()
        if (!addressChanged && !shouldProbe) return

        launchAction {
            val previousGeneration = serverUrlResolver.resolution.value.generation
            if (addressChanged) {
                // The resolver already observes changes to the saved address.
                settingsRepository.putLanServerUrl(url)
                appliedLanServerUrl = url
                lanServerUrl = url
            } else {
                serverUrlResolver.refresh()
            }
            if (shouldProbe) awaitProbe(previousGeneration)
        }
    }

    private suspend fun awaitProbe(previousGeneration: Long) {
        withTimeoutOrNull(PROBE_RESULT_WAIT_MILLIS) {
            serverUrlResolver.resolution.first {
                it.generation > previousGeneration && it !is ServerUrlResolution.Pending
            }
        }
    }

    private fun probeBusy(): Boolean =
        isWorking || serverUrlResolver.connectionStatus.value == ServerConnectionStatus.CheckingLan

    private fun launchAction(action: suspend () -> Unit) {
        isWorking = true
        saveFailed = false
        screenModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                saveFailed = true
            } finally {
                isWorking = false
            }
        }
    }

    private fun validateOptionalLanUrl(url: String): ServerUrlValidationError? =
        url.trim().takeIf { it.isNotEmpty() }?.let(::validateServerUrl)
}

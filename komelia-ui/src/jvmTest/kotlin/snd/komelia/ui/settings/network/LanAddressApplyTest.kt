package snd.komelia.ui.settings.network

import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.ServerConnectionStatus
import snd.komelia.settings.ServerUrlResolution
import snd.komelia.settings.ServerUrlResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class, InternalVoyagerApi::class)
class LanAddressApplyTest {
    @Test
    fun typingDoesNotWriteAnAddressOrTriggerAProbe() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val navigatorOwner = "network-address-apply"
        val saves = mutableListOf<String>()
        var failSave = false
        var checkedUrl = "http://old.test"
        var probeCount = 0
        val primaryUrl = "https://primary.test"
        val resolver = object : ServerUrlResolver {
            override val effectiveServerUrl = MutableStateFlow(primaryUrl)
            override val connectionStatus = MutableStateFlow<ServerConnectionStatus>(ServerConnectionStatus.Primary)
            override val resolution = MutableStateFlow<ServerUrlResolution>(ServerUrlResolution.Resolved(0, primaryUrl, primaryUrl))
            var refreshes = 0

            override fun refresh() {
                refreshes++
                startProbe()
            }

            fun startProbe() {
                if (checkedUrl.isBlank()) return
                probeCount++
                resolution.value = ServerUrlResolution.Pending(resolution.value.generation + 1, primaryUrl)
                connectionStatus.value = ServerConnectionStatus.CheckingLan
            }

            fun completeProbe(reachable: Boolean) {
                val result = if (reachable) checkedUrl else primaryUrl
                connectionStatus.value = if (reachable) ServerConnectionStatus.Lan(checkedUrl)
                else ServerConnectionStatus.LanUnavailable(checkedUrl)
                effectiveServerUrl.value = result
                resolution.value = ServerUrlResolution.Resolved(resolution.value.generation, primaryUrl, result)
            }
        }
        val repository = Proxy.newProxyInstance(
            CommonSettingsRepository::class.java.classLoader,
            arrayOf(CommonSettingsRepository::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getLanServerUrl" -> flowOf("http://old.test")
                "getLanAutoSwitchEnabled" -> flowOf(true)
                "putLanServerUrl" -> {
                    if (failSave) throw IOException("synthetic storage failure")
                    checkedUrl = args[0] as String
                    saves += checkedUrl
                    resolver.startProbe()
                    Unit
                }
                else -> error("Unexpected call: ${method.name}")
            }
        } as CommonSettingsRepository
        val model = ScreenModelStore.getOrPut(navigatorOwner, null) { NetworkSettingsViewModel(repository, resolver) }
        try {
            model.initialize()
            advanceUntilIdle()
            model.onLanServerUrlChange("http://new.test")
            advanceUntilIdle()
            assertEquals(emptyList(), saves)
            assertEquals(0, resolver.refreshes)

            model.checkLanConnection()
            model.checkLanConnection()
            runCurrent()
            assertTrue(model.isWorking)
            assertEquals(listOf("http://new.test"), saves)
            assertEquals(1, probeCount)
            assertEquals(0, resolver.refreshes)
            resolver.completeProbe(false)
            runCurrent()
            assertFalse(model.isWorking)
            assertEquals(primaryUrl, resolver.effectiveServerUrl.value)

            model.checkLanConnection()
            runCurrent()
            assertEquals(1, resolver.refreshes)
            assertEquals(2, probeCount)
            resolver.completeProbe(true)
            runCurrent()
            assertEquals("http://new.test", resolver.effectiveServerUrl.value)

            failSave = true
            model.onLanServerUrlChange("http://next.test")
            model.checkLanConnection()
            runCurrent()
            assertTrue(model.saveFailed)
            assertEquals("http://next.test", model.lanServerUrl)
            assertEquals("http://new.test", model.appliedLanServerUrl)
            assertEquals(2, probeCount)

            failSave = false
            model.onLanServerUrlChange("")
            model.checkLanConnection()
            runCurrent()
            assertEquals(listOf("http://new.test", ""), saves)
            assertEquals("", model.appliedLanServerUrl)
            assertEquals(2, probeCount)
        } finally {
            ScreenModelStore.onDisposeNavigator(navigatorOwner)
            Dispatchers.resetMain()
        }
    }
}

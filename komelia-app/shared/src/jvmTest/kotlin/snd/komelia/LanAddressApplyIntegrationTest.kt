package snd.komelia

import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import snd.komelia.db.AppSettings
import snd.komelia.db.SettingsStateWrapper
import snd.komelia.db.repository.SettingsRepositoryWrapper
import snd.komelia.settings.ServerConnectionStatus
import snd.komelia.ui.settings.network.NetworkSettingsViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class, InternalVoyagerApi::class)
class LanAddressApplyIntegrationTest {
    @Test
    fun savedAddressTriggersOneHttpProbeAndAnUnreachableLanFallsBack() = runTest {
        val probeRequests = AtomicInteger()
        val reachable = AtomicBoolean(true)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v2/users/me") { exchange ->
            probeRequests.incrementAndGet()
            exchange.sendResponseHeaders(if (reachable.get()) 200 else 503, -1)
            exchange.close()
        }
        server.start()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = "lan-address-http-integration"
        try {
            val primary = "https://primary.test"
            val lan = "http://127.0.0.1:${server.address.port}"
            val saves = mutableListOf<String>()
            var allowSaves = true
            val settings = SettingsRepositoryWrapper(
                SettingsStateWrapper(AppSettings(serverUrl = primary, lanAutoSwitchEnabled = true)) { saved ->
                    if (!allowSaves) throw IOException("synthetic storage failure")
                    saves += saved.lanServerUrl
                }
            )
            val resolver = DefaultServerUrlResolver(
                MutableStateFlow(primary),
                settings.getLanServerUrl().stateIn(backgroundScope, SharingStarted.Eagerly, ""),
                settings.getLanAutoSwitchEnabled().stateIn(backgroundScope, SharingStarted.Eagerly, true),
                emptyFlow(),
                LanServerProbe { url ->
                    val connection = URI("$url/api/v2/users/me").toURL().openConnection() as HttpURLConnection
                    try {
                        connection.connectTimeout = 1_000
                        connection.readTimeout = 1_000
                        connection.responseCode == 200
                    } finally {
                        connection.disconnect()
                    }
                },
                backgroundScope,
            )
            val model = ScreenModelStore.getOrPut(owner, null) { NetworkSettingsViewModel(settings, resolver) }
            model.initialize()
            runCurrent()
            model.onLanServerUrlChange(lan)
            runCurrent()
            assertEquals(0, probeRequests.get())
            assertTrue(saves.isEmpty())

            model.checkLanConnection()
            model.checkLanConnection()
            runCurrent()
            assertEquals(listOf(lan), saves)
            assertEquals(1, probeRequests.get())
            assertEquals(lan, resolver.effectiveServerUrl.value)
            assertFalse(model.isWorking)

            reachable.set(false)
            model.checkLanConnection()
            runCurrent()
            assertIs<ServerConnectionStatus.LanUnavailable>(resolver.connectionStatus.value)
            assertEquals(primary, resolver.effectiveServerUrl.value)
            assertEquals(2, probeRequests.get())
            assertEquals(listOf(lan), saves)

            allowSaves = false
            model.onLanServerUrlChange("")
            model.checkLanConnection()
            runCurrent()
            assertTrue(model.saveFailed)
            assertEquals(lan, model.appliedLanServerUrl)
            assertEquals("", model.lanServerUrl)

            allowSaves = true
            model.checkLanConnection()
            runCurrent()
            assertEquals(listOf(lan, ""), saves)
            assertEquals(2, probeRequests.get())
            assertEquals(primary, resolver.effectiveServerUrl.value)
        } finally {
            ScreenModelStore.onDisposeNavigator(owner)
            Dispatchers.resetMain()
            server.stop(0)
        }
    }
}

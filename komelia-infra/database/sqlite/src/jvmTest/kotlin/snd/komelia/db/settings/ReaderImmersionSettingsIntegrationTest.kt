package snd.komelia.db.settings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.flywaydb.core.Flyway
import snd.komelia.db.AppSettings
import snd.komelia.db.KomeliaDatabase
import snd.komelia.db.SettingsStateWrapper
import snd.komelia.db.migrations.AppMigrations
import snd.komelia.db.repository.SettingsRepositoryWrapper
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderImmersionSettingsIntegrationTest {

    @Test
    fun upgradeFromV20PreservesRowsAndAppliesSafeImmersionDefaults() = runBlocking {
        val directory = createTempDirectory("komelia-immersion-v20").toString()
        val url = "jdbc:sqlite:$directory/komelia.sqlite"
        Flyway.configure().dataSource(url, null, null).resourceProvider(AppMigrations())
            .javaMigrationClassProvider(AppMigrations()).target("20").load().migrate()

        val seeded = AppSettings(username = "reader@example.invalid", serverUrl = "https://catalog.invalid", cardWidth = 180)
        saveVersion17AppSettings(url, seeded)

        val migrated = ExposedSettingsRepository(KomeliaDatabase(directory).app).get()
        assertEquals(seeded, migrated)
        assertFalse(migrated!!.readerKeepScreenOn)
        assertNull(migrated.readerScreenBrightness)
        assertTrue(migrated.readerStatusBarEnabled)
    }

    @Test
    fun wrapperPersistsClampedBrightnessKeepScreenOnAndStatusBar() = runBlocking {
        val directory = createTempDirectory("komelia-immersion-roundtrip").toString()
        val repo1 = ExposedSettingsRepository(KomeliaDatabase(directory).app)
        val initial = repo1.get() ?: AppSettings()
        val wrapper = SettingsRepositoryWrapper(
            SettingsStateWrapper(initial) { repo1.save(it) }
        )

        wrapper.putReaderKeepScreenOn(true)
        wrapper.putReaderScreenBrightness(0.001f)
        wrapper.putReaderStatusBarEnabled(false)

        val reloaded = ExposedSettingsRepository(KomeliaDatabase(directory).app).get()!!
        assertTrue(reloaded.readerKeepScreenOn)
        assertEquals(0.02f, reloaded.readerScreenBrightness)
        assertFalse(reloaded.readerStatusBarEnabled)

        wrapper.putReaderScreenBrightness(null)
        assertNull(wrapper.getReaderScreenBrightness().first())
    }
}

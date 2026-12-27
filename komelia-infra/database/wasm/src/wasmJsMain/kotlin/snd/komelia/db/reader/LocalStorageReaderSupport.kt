package snd.komelia.db.reader

import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.w3c.dom.set
import snd.komelia.db.LocalStorageJson

internal inline fun <reified T> readStorageMapWithRecovery(
    key: String,
    json: Json = LocalStorageJson.json,
): Map<String, T> {
    val raw = localStorage.getItem(key) ?: return emptyMap()
    return try {
        json.decodeFromString<Map<String, T>>(raw)
    } catch (_: Exception) {
        runCatching {
            val backupKey = "${key}_corrupt_backup"
            if (localStorage.getItem(backupKey) == null) {
                localStorage[backupKey] = raw
            }
        }
        emptyMap()
    }
}

internal fun <T> writeStorageMap(
    key: String,
    value: Map<String, T>,
    serializer: KSerializer<Map<String, T>>,
    json: Json = LocalStorageJson.json,
) {
    localStorage[key] = json.encodeToString(serializer, value)
}

internal fun registerCrossTabStorageListener(changes: MutableStateFlow<Long>) {
    runCatching {
        window.addEventListener("storage") {
            changes.value += 1
        }
    }
}

// Reader storage operations run synchronously on the browser event loop.
// Free changed values first so a quota failure leaves space for the originals.
object ReaderStorageTransaction : snd.komelia.db.TransactionTemplate {
    private val keys = listOf(
        readerAnnotationsKey, readerBookmarksKey, readingSessionsKey, readingCompletionsKey, readingGoalsKey,
    )

    override suspend fun <T> execute(statement: suspend () -> T): T {
        val before = keys.associateWith { localStorage.getItem(it) }
        try {
            return statement()
        } catch (failure: Throwable) {
            val changed = before.filter { (key, value) -> localStorage.getItem(key) != value }
            changed.keys.forEach { localStorage.removeItem(it) }
            changed.forEach { (key, value) ->
                if (value != null) {
                    localStorage[key] = value
                }
            }
            throw failure
        }
    }
}

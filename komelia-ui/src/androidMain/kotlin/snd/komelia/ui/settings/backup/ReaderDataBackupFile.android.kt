package snd.komelia.ui.settings.backup

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.writeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import snd.komelia.reader.MAX_BACKUP_BYTES

actual suspend fun saveReaderBackupJsonFile(
    suggestedFileName: String,
    jsonContent: String,
): Boolean {
    val target = FileKit.openFileSaver(
        suggestedName = suggestedFileName,
        extension = "json",
    ) ?: return false
    withContext(Dispatchers.IO) {
        target.writeString(jsonContent)
    }
    return true
}

actual suspend fun readReaderBackupJsonFile(): String? {
    val file = FileKit.openFilePicker(
        type = FileKitType.File(listOf("json")),
        mode = FileKitMode.Single,
    ) ?: return null
    return withContext(Dispatchers.IO) {
        val bytes = file.readBytes()
        require(bytes.size <= MAX_BACKUP_BYTES) { "Backup file exceeds 20 MB limit" }
        bytes.decodeToString()
    }
}

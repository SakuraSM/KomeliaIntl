package snd.komelia.ui.settings.backup

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.readBytes
import snd.komelia.reader.MAX_BACKUP_BYTES
import kotlin.js.ExperimentalWasmJsInterop

actual suspend fun saveReaderBackupJsonFile(
    suggestedFileName: String,
    jsonContent: String,
): Boolean {
    triggerBrowserJsonDownload("$suggestedFileName.json", jsonContent)
    return true
}

actual suspend fun readReaderBackupJsonFile(): String? {
    val file = FileKit.openFilePicker(
        type = FileKitType.File(listOf("json")),
        mode = FileKitMode.Single,
    ) ?: return null
    val bytes = file.readBytes()
    require(bytes.size <= MAX_BACKUP_BYTES) { "Backup file exceeds 20 MB limit" }
    return bytes.decodeToString()
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun triggerBrowserJsonDownload(fileName: String, content: String) {
    js(
        """
        const blob = new Blob([content], { type: 'application/json;charset=utf-8' });
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = fileName;
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        URL.revokeObjectURL(url);
        """
    )
}

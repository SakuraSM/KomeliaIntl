package snd.komelia.ui.settings.backup

expect suspend fun saveReaderBackupJsonFile(
    suggestedFileName: String,
    jsonContent: String,
): Boolean

expect suspend fun readReaderBackupJsonFile(): String?

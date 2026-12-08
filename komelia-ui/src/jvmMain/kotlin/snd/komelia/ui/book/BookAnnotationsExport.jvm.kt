package snd.komelia.ui.book

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.writeString

actual suspend fun saveBookAnnotationsMarkdownFile(
    suggestedFileName: String,
    markdown: String,
): Boolean {
    val target = FileKit.openFileSaver(
        suggestedName = suggestedFileName,
        extension = "md",
    ) ?: return false
    target.writeString(markdown)
    return true
}

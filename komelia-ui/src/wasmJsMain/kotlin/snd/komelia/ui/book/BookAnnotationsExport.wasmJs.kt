package snd.komelia.ui.book

import kotlin.js.ExperimentalWasmJsInterop

actual suspend fun saveBookAnnotationsMarkdownFile(
    suggestedFileName: String,
    markdown: String,
): Boolean {
    triggerBrowserMarkdownDownload("$suggestedFileName.md", markdown)
    return true
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun triggerBrowserMarkdownDownload(fileName: String, content: String) {
    js(
        """
        const blob = new Blob([content], { type: 'text/markdown;charset=utf-8' });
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

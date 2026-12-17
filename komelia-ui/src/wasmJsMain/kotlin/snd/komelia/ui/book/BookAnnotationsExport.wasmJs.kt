package snd.komelia.ui.book

import kotlin.io.encoding.Base64
import kotlin.js.ExperimentalWasmJsInterop

actual suspend fun saveBookAnnotationsMarkdownFile(
    suggestedFileName: String,
    markdown: String,
): Boolean {
    triggerBrowserMarkdownDownload("$suggestedFileName.md", markdown)
    return true
}

actual suspend fun saveBookQuoteCardPngFile(
    suggestedFileName: String,
    pngBytes: ByteArray,
): Boolean {
    if (pngBytes.isEmpty()) return false
    triggerBrowserPngDownload("$suggestedFileName.png", Base64.encode(pngBytes))
    return true
}

actual fun renderBookQuoteCardPngBytes(
    quote: String,
    note: String,
    bookTitle: String,
    chapterTitle: String,
    accentHex: String,
): ByteArray? = null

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

@OptIn(ExperimentalWasmJsInterop::class)
private fun triggerBrowserPngDownload(fileName: String, base64Content: String) {
    js(
        """
        const binary = atob(base64Content);
        const bytes = new Uint8Array(binary.length);
        for (let i = 0; i < binary.length; i++) {
          bytes[i] = binary.charCodeAt(i);
        }
        const blob = new Blob([bytes], { type: 'image/png' });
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

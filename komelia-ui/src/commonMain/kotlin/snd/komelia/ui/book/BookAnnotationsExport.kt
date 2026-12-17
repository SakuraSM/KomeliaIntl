package snd.komelia.ui.book

expect suspend fun saveBookAnnotationsMarkdownFile(
    suggestedFileName: String,
    markdown: String,
): Boolean

expect suspend fun saveBookQuoteCardPngFile(
    suggestedFileName: String,
    pngBytes: ByteArray,
): Boolean

expect fun renderBookQuoteCardPngBytes(
    quote: String,
    note: String,
    bookTitle: String,
    chapterTitle: String,
    accentHex: String,
): ByteArray?

package snd.komelia.ui.book

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_cancel
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_copied
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_copy_markdown
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_count
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_delete
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_edit_note
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_export_markdown
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_image_saved
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_note_hint
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_note_label
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_save
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_save_file
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_save_image
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_saved
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_share_image
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_style_highlight
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_style_underline
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_style_wavy
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_view_all
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.navigation_close_settings
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import snd.komelia.AppNotification
import snd.komelia.AppNotifications
import snd.komelia.image.PageShareService
import snd.komelia.image.SharedPageImage
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.reader.DEFAULT_ANNOTATION_COLOR
import snd.komelia.reader.READER_ANNOTATION_PALETTE
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.formatAnnotationsAsMarkdown
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.common.components.KomeliaModalBottomSheet
import snd.komelia.ui.dialogs.BasicAppDialog
import snd.komelia.ui.reader.EpubScreen
import snd.komelia.ui.readerHostNavigator
import kotlin.time.Clock

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BookAnnotationsSection(
    book: KomeliaBook,
    readingContext: BookSiblingsContext,
    annotationRepository: ReaderAnnotationRepository,
    notifications: AppNotifications,
    pageShareService: PageShareService? = null,
) {
    if (book.media.mediaType != "application/epub+zip") return

    val annotations by remember(book.id.value, annotationRepository) {
        annotationRepository.observeByBook(book.id.value)
    }.collectAsState(initial = emptyList())

    if (annotations.isEmpty()) return

    val navigator = LocalNavigator.currentOrThrow
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showAllSheet by rememberSaveable(book.id.value) { mutableStateOf(false) }
    var editingAnnotation by remember { mutableStateOf<ReaderAnnotation?>(null) }

    val openAnnotation: (ReaderAnnotation) -> Unit = { annotation ->
        showAllSheet = false
        navigator.readerHostNavigator().push(
            EpubScreen(
                bookId = book.id,
                bookSiblingsContext = readingContext,
                book = book,
                initialChapterHref = annotation.chapterHref.ifBlank { null },
                initialAnnotationId = annotation.id.ifBlank { null },
            )
        )
    }

    val copyMarkdown: () -> Unit = {
        val md = formatAnnotationsAsMarkdown(
            bookTitle = book.metadata.title,
            annotations = annotations,
        )
        clipboard.setText(AnnotatedString(md))
        scope.launch {
            notifications.add(AppNotification.Success(getString(Res.string.book_annotations_copied)))
        }
    }

    val saveMarkdownFile: () -> Unit = {
        val md = formatAnnotationsAsMarkdown(
            bookTitle = book.metadata.title,
            annotations = annotations,
        )
        val safeTitle = book.metadata.title.trim().replace(Regex("""[\\/:*?"<>|]+"""), "_").ifBlank { "notes" }
        notifications.runCatchingToNotifications(scope) {
            if (saveBookAnnotationsMarkdownFile("$safeTitle-notes", md)) {
                notifications.add(AppNotification.Success(getString(Res.string.book_annotations_saved)))
            }
        }
    }

    val exportQuoteCard: (ReaderAnnotation, String?, String?, Boolean) -> Unit =
        { annotation, overrideNote, overrideColor, preferShare ->
            val safeTitle = book.metadata.title.trim().replace(Regex("""[\\/:*?"<>|]+"""), "_").ifBlank { "quote" }
            val bytes = renderBookQuoteCardPngBytes(
                quote = annotation.quoteText,
                note = overrideNote ?: annotation.noteText,
                bookTitle = book.metadata.title,
                chapterTitle = annotation.chapterTitle,
                accentHex = overrideColor ?: annotation.color,
            )
            if (bytes != null) {
                notifications.runCatchingToNotifications(scope) {
                    if (preferShare && pageShareService != null) {
                        pageShareService.share(SharedPageImage(encodedImage = bytes, pageNumber = 1))
                    } else if (saveBookQuoteCardPngFile("$safeTitle-card", bytes)) {
                        notifications.add(AppNotification.Success(getString(Res.string.book_annotations_image_saved)))
                    }
                }
            }
        }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.book_annotations_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(Res.string.book_annotations_count, annotations.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = copyMarkdown) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(Res.string.book_annotations_export_markdown),
                )
            }
            TextButton(onClick = { showAllSheet = true }) {
                Text(
                    text = stringResource(Res.string.book_annotations_view_all),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        annotations.take(3).forEach { annotation ->
            AnnotationPreviewRow(
                annotation = annotation,
                onClick = { openAnnotation(annotation) },
            )
        }
    }

    if (showAllSheet) {
        KomeliaModalBottomSheet(onDismissRequest = { showAllSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.book_annotations_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "${book.metadata.title} · ${stringResource(Res.string.book_annotations_count, annotations.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { showAllSheet = false }) {
                        Icon(Icons.Rounded.Close, stringResource(Res.string.navigation_close_settings))
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    TextButton(
                        onClick = copyMarkdown,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(Res.string.book_annotations_copy_markdown),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    TextButton(
                        onClick = saveMarkdownFile,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(Res.string.book_annotations_save_file),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                annotations.forEach { annotation ->
                    BookAnnotationCard(
                        annotation = annotation,
                        onOpen = { openAnnotation(annotation) },
                        onSaveImage = if (pageShareService != null) {
                            { exportQuoteCard(annotation, null, null, false) }
                        } else null,
                        onShareImage = { exportQuoteCard(annotation, null, null, true) },
                        onEditNote = { editingAnnotation = annotation },
                        onDelete = {
                            scope.launch {
                                annotationRepository.delete(book.id.value, annotation.id)
                            }
                        },
                    )
                }
            }
        }
    }

    editingAnnotation?.let { target ->
        AnnotationNoteEditDialog(
            annotation = target,
            onDismiss = { editingAnnotation = null },
            onShareImage = { noteText, color ->
                exportQuoteCard(target, noteText.trim(), color, true)
            },
            onSave = { noteText, color, style ->
                editingAnnotation = null
                scope.launch {
                    annotationRepository.upsert(
                        target.copy(
                            noteText = noteText.trim(),
                            color = color,
                            style = style,
                            updatedAt = Clock.System.now().toEpochMilliseconds(),
                            bookTitle = target.bookTitle.ifBlank { book.metadata.title },
                        )
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookAnnotationCard(
    annotation: ReaderAnnotation,
    onOpen: () -> Unit,
    onSaveImage: (() -> Unit)?,
    onShareImage: () -> Unit,
    onEditNote: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actionPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onOpen)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .heightIn(min = 24.dp)
                        .clip(CircleShape)
                        .background(parseAnnotationColor(annotation.color)),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = annotation.quoteText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (annotation.noteText.isNotBlank()) {
                        Text(
                            text = annotation.noteText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (annotation.chapterTitle.isNotBlank()) {
                        Text(
                            text = annotation.chapterTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (onSaveImage != null) {
                    TextButton(
                        onClick = onSaveImage,
                        contentPadding = actionPadding,
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(Res.string.book_annotations_save_image),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                TextButton(
                    onClick = onShareImage,
                    contentPadding = actionPadding,
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.book_annotations_share_image),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                TextButton(
                    onClick = onEditNote,
                    contentPadding = actionPadding,
                ) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.book_annotations_edit_note),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                TextButton(
                    onClick = onDelete,
                    contentPadding = actionPadding,
                ) {
                    Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.book_annotations_delete),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnotationPreviewRow(
    annotation: ReaderAnnotation,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .heightIn(min = 24.dp)
                .clip(CircleShape)
                .background(parseAnnotationColor(annotation.color)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = annotation.quoteText,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                annotation.noteText.takeIf { it.isNotBlank() },
                annotation.chapterTitle.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnnotationNoteEditDialog(
    annotation: ReaderAnnotation,
    onDismiss: () -> Unit,
    onShareImage: ((noteText: String, color: String) -> Unit)?,
    onSave: (noteText: String, color: String, style: ReaderAnnotationStyle) -> Unit,
) {
    var noteText by remember(annotation.id) { mutableStateOf(annotation.noteText) }
    var selectedColor by remember(annotation.id) { mutableStateOf(annotation.color.ifBlank { DEFAULT_ANNOTATION_COLOR }) }
    var selectedStyle by remember(annotation.id) { mutableStateOf(annotation.style) }

    BasicAppDialog(
        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(Res.string.book_annotations_edit_note),
                style = MaterialTheme.typography.titleLarge,
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .heightIn(min = 24.dp)
                            .clip(CircleShape)
                            .background(parseAnnotationColor(selectedColor)),
                    )
                    Text(
                        text = annotation.quoteText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                READER_ANNOTATION_PALETTE.forEach { hex ->
                    val active = hex.equals(selectedColor, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(parseAnnotationColor(hex))
                            .then(
                                if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable { selectedColor = hex },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) {
                            Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val styles = listOf(
                    ReaderAnnotationStyle.HIGHLIGHT to stringResource(Res.string.book_annotations_style_highlight),
                    ReaderAnnotationStyle.UNDERLINE to stringResource(Res.string.book_annotations_style_underline),
                    ReaderAnnotationStyle.WAVY to stringResource(Res.string.book_annotations_style_wavy),
                )
                styles.forEach { (style, label) ->
                    FilterChip(
                        selected = selectedStyle == style,
                        onClick = { selectedStyle = style },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
            }
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text(stringResource(Res.string.book_annotations_note_label)) },
                placeholder = { Text(stringResource(Res.string.book_annotations_note_hint)) },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (onShareImage != null) {
                    TextButton(onClick = { onShareImage(noteText, selectedColor) }) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(Res.string.book_annotations_share_image),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(Res.string.book_annotations_cancel),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                FilledTonalButton(onClick = { onSave(noteText, selectedColor, selectedStyle) }) {
                    Text(
                        text = stringResource(Res.string.book_annotations_save),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

internal fun parseAnnotationColor(hex: String): Color {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return Color(0xFFFACC15)
    return when (clean.length) {
        6 -> Color((0xFF000000L or parsed).toInt())
        8 -> Color(parsed.toInt())
        else -> Color(0xFFFACC15)
    }
}

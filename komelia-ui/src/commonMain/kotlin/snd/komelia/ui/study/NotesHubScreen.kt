package snd.komelia.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_cancel
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_copied
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_copy_markdown
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_delete
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_edit_note
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_export_markdown
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_save_file
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_saved
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_style_highlight
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_style_underline
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_style_wavy
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.navigation_back
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_all_books
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_book_unavailable
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_clear_filters
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_clear_search
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_delete_confirm_message
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_delete_confirm_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_empty_subtitle
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_empty_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_export_obsidian
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_more_filters
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_more_filters_active
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_no_results_subtitle
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_no_results_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_notes_only
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_obsidian_saved
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_search_hint
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_select_book
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_summary
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.notes_hub_unknown_book
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import snd.komelia.AppNotification
import snd.komelia.DefaultDateTimeFormats
import snd.komelia.image.SharedPageImage
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.reader.READER_ANNOTATION_PALETTE
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.reader.formatMultiBookAnnotationsAsMarkdown
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LocalKomeliaLayout
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.ReadingDesign
import snd.komelia.ui.book.AnnotationNoteEditDialog
import snd.komelia.ui.book.parseAnnotationColor
import snd.komelia.ui.book.renderBookQuoteCardPngBytes
import snd.komelia.ui.book.saveBookAnnotationsMarkdownFile
import snd.komelia.ui.common.components.BrowsePageHeader
import snd.komelia.ui.common.components.EmptyState
import snd.komelia.ui.common.components.KomeliaPageScaffold
import snd.komelia.ui.common.components.LocalNavigationBarInset
import snd.komelia.ui.dialogs.BasicAppDialog
import snd.komelia.ui.platform.BackPressHandler
import snd.komelia.ui.reader.EpubScreen
import snd.komelia.ui.readerHostNavigator
import snd.komga.client.book.KomgaBookId
import kotlin.time.Clock
import kotlin.time.Instant

private val NOTES_CARD_SHAPE = RoundedCornerShape(20.dp)
private val NOTES_PANEL_SHAPE = RoundedCornerShape(16.dp)
private const val MIN_REAL_EPOCH_MS = 946_684_800_000L // 2000-01-01T00:00:00Z

class NotesHubScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val factory = LocalViewModelFactory.current
        val annotationRepo = factory.getReaderAnnotationRepository()
        val notifications = factory.getAppNotifications()
        val pageShareService = factory.getPageShareService()
        val clipboard = LocalClipboardManager.current
        val scope = rememberCoroutineScope()

        val annotations by remember(annotationRepo) {
            annotationRepo.observeAll()
        }.collectAsState(initial = emptyList())

        val resolvedBooks = remember { mutableStateMapOf<String, KomeliaBook>() }
        val resolvedTitles = remember { mutableStateMapOf<String, String>() }
        val resolvedAuthors = remember { mutableStateMapOf<String, String>() }
        val attemptedIds = remember { mutableStateMapOf<String, Boolean>() }

        suspend fun resolveBook(bookId: String): KomeliaBook? {
            resolvedBooks[bookId]?.let { return it }
            val typedId = KomgaBookId(bookId)
            val primary = runCatching { factory.getBookApi(typedId).getOne(typedId) }.getOrNull()
            val offline = primary ?: runCatching { factory.getOfflineBookApi()?.getOne(typedId) }.getOrNull()
            if (offline != null) {
                resolvedBooks[bookId] = offline
                resolvedTitles[bookId] = offline.metadata.title
                val author = offline.metadata.authors.joinToString(", ") { it.name }.trim()
                if (author.isNotEmpty()) resolvedAuthors[bookId] = author
            }
            return offline
        }

        LaunchedEffect(annotations) {
            val bookIds = annotations.map { it.bookId }.distinct()
            for (bookId in bookIds) {
                if (attemptedIds[bookId] == true) continue
                attemptedIds[bookId] = true
                try {
                    resolveBook(bookId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }

        var query by rememberSaveable { mutableStateOf("") }
        var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
        var selectedColor by rememberSaveable { mutableStateOf<String?>(null) }
        var selectedStyleName by rememberSaveable { mutableStateOf<String?>(null) }
        var notesOnly by rememberSaveable { mutableStateOf(false) }

        val filter = NotesHubFilterState(
            query = query,
            bookId = selectedBookId,
            color = selectedColor,
            style = selectedStyleName?.let { ReaderAnnotationStyle.fromWireValue(it) },
            notesOnly = notesOnly,
        )

        NotesHubContent(
            annotations = annotations,
            filter = filter,
            resolvedTitles = resolvedTitles,
            onFilterChange = { next ->
                query = next.query
                selectedBookId = next.bookId
                selectedColor = next.color
                selectedStyleName = next.style?.wireValue
                notesOnly = next.notesOnly
            },
            onBack = { navigator.pop() },
            onOpenInBook = { annotation ->
                scope.launch {
                    val book = resolveBook(annotation.bookId)
                    if (book != null) {
                        navigator.readerHostNavigator().push(
                            EpubScreen(
                                bookId = book.id,
                                bookSiblingsContext = BookSiblingsContext.Series,
                                book = book,
                                initialChapterHref = annotation.chapterHref.ifBlank { null },
                                initialAnnotationId = annotation.id.ifBlank { null },
                            )
                        )
                    } else {
                        notifications.add(AppNotification.Normal(getString(Res.string.notes_hub_book_unavailable)))
                    }
                }
            },
            onUpdateAnnotation = { updated ->
                scope.launch { annotationRepo.upsert(updated) }
            },
            onDeleteAnnotation = { annotation ->
                scope.launch { annotationRepo.delete(annotation.bookId, annotation.id) }
            },
            onShareQuoteImage = if (pageShareService != null) {
                { annotation, noteText, color ->
                    val bookTitle = resolvedTitles[annotation.bookId]
                        ?: annotation.bookTitle.ifBlank { annotation.bookId }
                    val png = renderBookQuoteCardPngBytes(
                        quote = annotation.quoteText,
                        note = noteText,
                        bookTitle = bookTitle,
                        chapterTitle = annotation.chapterTitle,
                        accentHex = color,
                    )
                    if (png != null) {
                        scope.launch {
                            pageShareService.share(SharedPageImage(encodedImage = png, pageNumber = 1))
                        }
                    }
                }
            } else null,
            onCopyMarkdown = { filtered ->
                val md = formatMultiBookAnnotationsAsMarkdown(
                    annotations = filtered,
                    bookTitles = resolvedTitles,
                    bookAuthors = resolvedAuthors,
                )
                clipboard.setText(AnnotatedString(md))
                scope.launch { notifications.add(AppNotification.Success(getString(Res.string.book_annotations_copied))) }
            },
            onSaveMarkdown = { filtered, obsidian ->
                val dateText = DefaultDateTimeFormats.localDateFormat.format(
                    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                )
                val md = formatMultiBookAnnotationsAsMarkdown(
                    annotations = filtered,
                    bookTitles = resolvedTitles,
                    bookAuthors = resolvedAuthors,
                    obsidianFrontmatter = obsidian,
                    exportedDate = dateText,
                )
                val fileName = if (obsidian) "komelia-obsidian-notes-$dateText" else "komelia-notes-$dateText"
                notifications.runCatchingToNotifications(scope) {
                    if (saveBookAnnotationsMarkdownFile(fileName, md)) {
                        val msg = if (obsidian) {
                            getString(Res.string.notes_hub_obsidian_saved)
                        } else {
                            getString(Res.string.book_annotations_saved)
                        }
                        notifications.add(AppNotification.Success(msg))
                    }
                }
            },
        )
        BackPressHandler { navigator.pop() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotesHubContent(
    annotations: List<ReaderAnnotation>,
    filter: NotesHubFilterState,
    resolvedTitles: Map<String, String>,
    onFilterChange: (NotesHubFilterState) -> Unit,
    onBack: () -> Unit,
    onOpenInBook: (ReaderAnnotation) -> Unit,
    onUpdateAnnotation: (ReaderAnnotation) -> Unit,
    onDeleteAnnotation: (ReaderAnnotation) -> Unit,
    onShareQuoteImage: ((ReaderAnnotation, noteText: String, color: String) -> Unit)? = null,
    onCopyMarkdown: (List<ReaderAnnotation>) -> Unit,
    onSaveMarkdown: (List<ReaderAnnotation>, obsidian: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = LocalKomeliaLayout.current
    val filtered = remember(annotations, filter, resolvedTitles.toMap()) {
        filterNotesHubAnnotations(annotations, filter, resolvedTitles)
    }
    val bookOptions = remember(annotations, resolvedTitles.toMap()) {
        extractNotesHubBooks(annotations, resolvedTitles)
    }
    var exportMenuOpen by remember { mutableStateOf(false) }
    var bookMenuOpen by remember { mutableStateOf(false) }
    var showExtraFilters by rememberSaveable { mutableStateOf(false) }
    var editingAnnotation by remember { mutableStateOf<ReaderAnnotation?>(null) }
    var deletingAnnotation by remember { mutableStateOf<ReaderAnnotation?>(null) }

    val extraFilterCount = (if (filter.color != null) 1 else 0) + (if (filter.style != null) 1 else 0)

    KomeliaPageScaffold(
        modifier = modifier,
        topBar = {
            BrowsePageHeader(
                title = stringResource(Res.string.notes_hub_title),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.navigation_back))
                    }
                },
                actions = {
                    if (filtered.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { exportMenuOpen = true },
                                modifier = Modifier.testTag("notes-hub-export-menu"),
                            ) {
                                Icon(Icons.Rounded.IosShare, stringResource(Res.string.book_annotations_export_markdown))
                            }
                            DropdownMenu(
                                expanded = exportMenuOpen,
                                onDismissRequest = { exportMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.book_annotations_copy_markdown)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        onCopyMarkdown(filtered)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.book_annotations_save_file)) },
                                    leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        onSaveMarkdown(filtered, false)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.notes_hub_export_obsidian)) },
                                    leadingIcon = { Icon(Icons.Rounded.Download, null) },
                                    onClick = {
                                        exportMenuOpen = false
                                        onSaveMarkdown(filtered, true)
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { topInset ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = layout.contentMaxWidth)
                    .fillMaxSize()
                    .padding(top = topInset)
                    .padding(horizontal = ReadingDesign.pageInset),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { onFilterChange(filter.copy(query = it)) },
                    placeholder = { Text(stringResource(Res.string.notes_hub_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (filter.query.isNotEmpty()) {
                            IconButton(onClick = { onFilterChange(filter.copy(query = "")) }) {
                                Icon(Icons.Rounded.Close, stringResource(Res.string.notes_hub_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("notes-hub-search"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (bookOptions.isNotEmpty()) {
                        Box {
                            val selectBookDesc = stringResource(Res.string.notes_hub_select_book)
                            val selectedLabel = filter.bookId?.let { id ->
                                bookOptions.firstOrNull { it.bookId == id }?.title
                            } ?: stringResource(Res.string.notes_hub_all_books)
                            FilterChip(
                                selected = filter.bookId != null,
                                onClick = { bookMenuOpen = true },
                                leadingIcon = { Icon(Icons.Rounded.FilterList, null, Modifier.size(16.dp)) },
                                label = {
                                    Text(
                                        text = selectedLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = selectBookDesc },
                            )
                            DropdownMenu(
                                expanded = bookMenuOpen,
                                onDismissRequest = { bookMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.notes_hub_all_books)) },
                                    onClick = {
                                        bookMenuOpen = false
                                        onFilterChange(filter.copy(bookId = null))
                                    },
                                )
                                bookOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text("${option.title} (${option.count})") },
                                        onClick = {
                                            bookMenuOpen = false
                                            onFilterChange(filter.copy(bookId = option.bookId))
                                        },
                                    )
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = filter.notesOnly,
                        onClick = { onFilterChange(filter.copy(notesOnly = !filter.notesOnly)) },
                        label = { Text(stringResource(Res.string.notes_hub_notes_only), maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("notes-hub-notes-only"),
                    )

                    FilterChip(
                        selected = showExtraFilters || extraFilterCount > 0,
                        onClick = { showExtraFilters = !showExtraFilters },
                        leadingIcon = {
                            if (filter.color != null) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(parseAnnotationColor(filter.color)),
                                )
                            } else {
                                Icon(Icons.Rounded.Tune, null, Modifier.size(16.dp))
                            }
                        },
                        label = {
                            Text(
                                text = if (extraFilterCount > 0) {
                                    stringResource(Res.string.notes_hub_more_filters_active, extraFilterCount)
                                } else {
                                    stringResource(Res.string.notes_hub_more_filters)
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("notes-hub-more-filters"),
                    )

                    if (filter.isActive) {
                        TextButton(onClick = { onFilterChange(NotesHubFilterState()) }) {
                            Text(stringResource(Res.string.notes_hub_clear_filters), maxLines = 1, softWrap = false)
                        }
                    }
                }

                AnimatedVisibility(visible = showExtraFilters) {
                    Surface(
                        shape = NOTES_PANEL_SHAPE,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("notes-hub-extra-filters"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                READER_ANNOTATION_PALETTE.forEach { hex ->
                                    val active = hex.equals(filter.color, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(parseAnnotationColor(hex))
                                            .then(
                                                if (active) {
                                                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .semantics { contentDescription = hex }
                                            .clickable {
                                                onFilterChange(filter.copy(color = if (active) null else hex))
                                            },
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
                                listOf(
                                    ReaderAnnotationStyle.HIGHLIGHT to stringResource(Res.string.book_annotations_style_highlight),
                                    ReaderAnnotationStyle.UNDERLINE to stringResource(Res.string.book_annotations_style_underline),
                                    ReaderAnnotationStyle.WAVY to stringResource(Res.string.book_annotations_style_wavy),
                                ).forEach { (style, label) ->
                                    FilterChip(
                                        selected = filter.style == style,
                                        onClick = {
                                            onFilterChange(filter.copy(style = if (filter.style == style) null else style))
                                        },
                                        label = { Text(label, maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                        }
                    }
                }

                val filteredBookCount = remember(filtered) { filtered.map { it.bookId }.distinct().size }
                if (annotations.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.notes_hub_summary, filtered.size, filteredBookCount),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                when {
                    annotations.isEmpty() -> {
                        EmptyState(
                            title = stringResource(Res.string.notes_hub_empty_title),
                            description = stringResource(Res.string.notes_hub_empty_subtitle),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    filtered.isEmpty() -> {
                        EmptyState(
                            title = stringResource(Res.string.notes_hub_no_results_title),
                            description = stringResource(Res.string.notes_hub_no_results_subtitle),
                            action = if (filter.isActive) {
                                {
                                    TextButton(onClick = { onFilterChange(NotesHubFilterState()) }) {
                                        Text(stringResource(Res.string.notes_hub_clear_filters))
                                    }
                                }
                            } else null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = LocalNavigationBarInset.current + 20.dp),
                        ) {
                            items(filtered, key = { it.id }) { annotation ->
                                val bookTitle = resolvedTitles[annotation.bookId]?.takeIf { it.isNotBlank() }
                                    ?: annotation.bookTitle.takeIf { it.isNotBlank() }
                                    ?: stringResource(Res.string.notes_hub_unknown_book, annotation.bookId.take(12))
                                NotesHubItemCard(
                                    annotation = annotation,
                                    bookTitle = bookTitle,
                                    onOpen = { onOpenInBook(annotation) },
                                    onEdit = { editingAnnotation = annotation },
                                    onDelete = { deletingAnnotation = annotation },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingAnnotation?.let { target ->
        AnnotationNoteEditDialog(
            annotation = target,
            onDismiss = { editingAnnotation = null },
            onShareImage = onShareQuoteImage?.let { share ->
                { noteText, color -> share(target, noteText.trim(), color) }
            },
            onSave = { noteText, color, style ->
                editingAnnotation = null
                onUpdateAnnotation(
                    target.copy(
                        noteText = noteText.trim(),
                        color = color,
                        style = style,
                        updatedAt = Clock.System.now().toEpochMilliseconds(),
                    )
                )
            },
        )
    }

    deletingAnnotation?.let { target ->
        BasicAppDialog(
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
            onDismissRequest = { deletingAnnotation = null },
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(Res.string.notes_hub_delete_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(Res.string.notes_hub_delete_confirm_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = { deletingAnnotation = null }) {
                        Text(stringResource(Res.string.book_annotations_cancel))
                    }
                    FilledTonalButton(
                        onClick = {
                            deletingAnnotation = null
                            onDeleteAnnotation(target)
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Text(stringResource(Res.string.book_annotations_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesHubItemCard(
    annotation: ReaderAnnotation,
    bookTitle: String,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val styleLabel = when (annotation.style) {
        ReaderAnnotationStyle.HIGHLIGHT -> stringResource(Res.string.book_annotations_style_highlight)
        ReaderAnnotationStyle.UNDERLINE -> stringResource(Res.string.book_annotations_style_underline)
        ReaderAnnotationStyle.WAVY -> stringResource(Res.string.book_annotations_style_wavy)
    }
    val dateLabel = remember(annotation.updatedAt, annotation.createdAt) {
        formatAnnotationDate(annotation.updatedAt.takeIf { it > 0L } ?: annotation.createdAt)
    }
    val metaText = remember(styleLabel, dateLabel) {
        listOfNotNull(styleLabel, dateLabel).joinToString(" · ")
    }

    Surface(
        shape = NOTES_CARD_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("notes-hub-card-${annotation.id}"),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onOpen)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = bookTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (annotation.chapterTitle.isNotBlank()) {
                    Text(
                        text = annotation.chapterTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = annotation.quoteText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (annotation.noteText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = annotation.noteText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(Res.string.book_annotations_edit_note),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = stringResource(Res.string.book_annotations_delete),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatAnnotationDate(epochMs: Long): String? {
    if (epochMs < MIN_REAL_EPOCH_MS) {
        return null
    }
    return runCatching {
        DefaultDateTimeFormats.localDateFormat.format(
            Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
        )
    }.getOrNull()
}

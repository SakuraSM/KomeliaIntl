package snd.komelia.ui.settings.backup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_apply_import
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_cancel_import
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_choice_keep_both
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_choice_keep_local
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_choice_use_imported
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_conflicts_heading
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_current_counts
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_description
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_export_button
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_export_failed
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_export_section
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_export_success
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_import_failed
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_import_invalid
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_import_section
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_import_success
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_imported_label
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_include_annotations
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_include_bookmarks
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_include_stats
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_local_label
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_preview_counts
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_preview_overlap_warning
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_preview_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_preview_unchanged
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_privacy_note
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_select_file
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_tombstone_conflict
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import snd.komelia.AppNotification
import snd.komelia.DefaultDateTimeFormats
import snd.komelia.reader.BackupConflictChoice
import snd.komelia.reader.BackupConflictItem
import snd.komelia.reader.BackupConflictKey
import snd.komelia.reader.BackupItemType
import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.ReaderBookmarkRepository
import snd.komelia.reader.ReaderDataBackupPreview
import snd.komelia.reader.ReaderDataBackupApplyResult
import snd.komelia.reader.StaleReaderPreviewException
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_preview_changed
import snd.komelia.reader.ReadingStatsRepository
import snd.komelia.reader.applyReaderDataBackup
import snd.komelia.reader.encodeReaderDataBackup
import snd.komelia.reader.exportReaderDataBackup
import snd.komelia.reader.parseReaderDataBackup
import snd.komelia.reader.ReaderDataBackupEnvelope
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.personal_data_legacy_preview
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_edit_goal_title
import snd.komelia.reader.previewReaderDataBackup
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.settings.SettingsScreenContainer
import kotlin.time.Clock

class PersonalDataBackupScreen : Screen {
    @Composable
    override fun Content() {
        val factory = LocalViewModelFactory.current
        val notifications = factory.getAppNotifications()
        SettingsScreenContainer(stringResource(Res.string.personal_data_title)) {
            PersonalDataBackupContent(
                annotationRepository = factory.getReaderAnnotationRepository(),
                bookmarkRepository = factory.getReaderBookmarkRepository(),
                statsRepository = factory.getReadingStatsRepository(),
                onSaveJson = { suggestedName, json ->
                    saveReaderBackupJsonFile(suggestedName, json)
                },
                importTransaction = factory::applyReaderImport,
                onLegacyPreview = factory::unassignedReadingData,
                onPickJson = {
                    readReaderBackupJsonFile()
                },
                onNotifySuccess = { message ->
                    notifications.add(AppNotification.Success(message))
                },
                onNotifyError = { message ->
                    notifications.add(AppNotification.Error(message))
                },
            )
        }
    }
}

@Composable
internal fun PersonalDataBackupContent(
    annotationRepository: ReaderAnnotationRepository,
    bookmarkRepository: ReaderBookmarkRepository,
    statsRepository: ReadingStatsRepository,
    onSaveJson: suspend (suggestedFileName: String, jsonContent: String) -> Boolean,
    onPickJson: suspend () -> String?,
    importTransaction: suspend (ReaderAnnotationRepository, suspend () -> ReaderDataBackupApplyResult) ->
        ReaderDataBackupApplyResult = { _, apply -> apply() },
    onLegacyPreview: (suspend () -> ReaderDataBackupEnvelope)? = null,
    onNotifySuccess: (String) -> Unit = {},
    onNotifyError: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val annotations by remember(annotationRepository) {
        annotationRepository.observeAll()
    }.collectAsState(initial = emptyList())
    val bookmarks by remember(bookmarkRepository) {
        bookmarkRepository.observeAll()
    }.collectAsState(initial = emptyList())
    val sessions by remember(statsRepository) {
        statsRepository.observeSessions()
    }.collectAsState(initial = emptyList())

    var includeAnnotations by remember { mutableStateOf(true) }
    var includeBookmarks by remember { mutableStateOf(true) }
    var includeStats by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var preview by remember(annotationRepository) { mutableStateOf<ReaderDataBackupPreview?>(null) }
    val choices = remember(annotationRepository) { mutableStateMapOf<BackupConflictKey, BackupConflictChoice>() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(Res.string.personal_data_description),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(Res.string.personal_data_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(
                    Res.string.personal_data_current_counts,
                    annotations.size,
                    bookmarks.size,
                    sessions.size,
                ),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }

        statusMessage?.let { msg ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth().testTag("backup-status-banner"),
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }
        errorMessage?.let { err ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().testTag("backup-error-banner"),
            ) {
                Text(
                    err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.personal_data_export_section),
                    style = MaterialTheme.typography.titleMedium,
                )
                BackupToggleRow(
                    label = stringResource(Res.string.personal_data_include_annotations),
                    checked = includeAnnotations,
                    onCheckedChange = { includeAnnotations = it },
                    modifier = Modifier.testTag("backup-toggle-annotations"),
                )
                BackupToggleRow(
                    label = stringResource(Res.string.personal_data_include_bookmarks),
                    checked = includeBookmarks,
                    onCheckedChange = { includeBookmarks = it },
                    modifier = Modifier.testTag("backup-toggle-bookmarks"),
                )
                BackupToggleRow(
                    label = stringResource(Res.string.personal_data_include_stats),
                    checked = includeStats,
                    onCheckedChange = { includeStats = it },
                    modifier = Modifier.testTag("backup-toggle-stats"),
                )
                Button(
                    enabled = !busy && (includeAnnotations || includeBookmarks || includeStats),
                    onClick = {
                        scope.launch {
                            busy = true
                            errorMessage = null
                            statusMessage = null
                            try {
                                val envelope = exportReaderDataBackup(
                                    annotationRepository = annotationRepository,
                                    bookmarkRepository = bookmarkRepository,
                                    statsRepository = statsRepository,
                                    includeAnnotations = includeAnnotations,
                                    includeBookmarks = includeBookmarks,
                                    includeStats = includeStats,
                                )
                                val encoded = encodeReaderDataBackup(envelope)
                                val dateText = DefaultDateTimeFormats.localDateFormat.format(
                                    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                                )
                                if (onSaveJson("komelia-reading-backup-$dateText", encoded)) {
                                    val msg = getString(Res.string.personal_data_export_success)
                                    statusMessage = msg
                                    onNotifySuccess(msg)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                val msg = getString(Res.string.personal_data_export_failed)
                                errorMessage = msg
                                onNotifyError(msg)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("backup-export-btn"),
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.personal_data_export_button))
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.personal_data_import_section),
                    style = MaterialTheme.typography.titleMedium,
                )
                fun previewImport(load: suspend () -> ReaderDataBackupEnvelope?) {
                    scope.launch {
                        busy = true
                        errorMessage = null
                        statusMessage = null
                        try {
                            preview = null
                            choices.clear()
                            val envelope = load() ?: return@launch
                            val nextPreview = previewReaderDataBackup(
                                envelope = envelope,
                                annotationRepository = annotationRepository,
                                bookmarkRepository = bookmarkRepository,
                                statsRepository = statsRepository,
                            )
                            nextPreview.conflicts.forEach { item ->
                                choices[item.key] = BackupConflictChoice.KEEP_LOCAL
                            }
                            preview = nextPreview
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val msg = getString(Res.string.personal_data_import_invalid, e.message ?: "error")
                            errorMessage = msg
                            onNotifyError(msg)
                        } finally {
                            busy = false
                        }
                    }
                }
                if (onLegacyPreview != null) {
                    OutlinedButton(
                        enabled = !busy,
                        modifier = Modifier.testTag("backup-legacy-preview"),
                        onClick = { previewImport(onLegacyPreview) },
                    ) {
                        Text(stringResource(Res.string.personal_data_legacy_preview))
                    }
                }
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        previewImport { onPickJson()?.let { parseReaderDataBackup(it).getOrThrow() } }
                    },
                    modifier = Modifier.testTag("backup-select-import-btn"),
                ) {
                    Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.personal_data_select_file))
                }

                preview?.let { activePreview ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(Res.string.personal_data_preview_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(
                            Res.string.personal_data_preview_counts,
                            activePreview.newAnnotations.count { it.deletedAt == null },
                            activePreview.newBookmarks.count { it.deletedAt == null },
                            activePreview.newSessions.count { it.deletedAt == null },
                            activePreview.newCompletions.count { it.deletedAt == null },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val totalUnchanged = activePreview.unchangedAnnotations +
                        activePreview.unchangedBookmarks +
                        activePreview.unchangedSessions +
                        activePreview.unchangedCompletions
                    Text(
                        text = stringResource(Res.string.personal_data_preview_unchanged, totalUnchanged),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (activePreview.overlappingSessionWarnings > 0) {
                        Text(
                            text = stringResource(
                                Res.string.personal_data_preview_overlap_warning,
                                activePreview.overlappingSessionWarnings,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }

                    if (activePreview.conflicts.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                Res.string.personal_data_conflicts_heading,
                                activePreview.conflicts.size,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        activePreview.conflicts.forEach { conflict ->
                            BackupConflictCard(
                                conflict = conflict,
                                choice = choices[conflict.key] ?: BackupConflictChoice.KEEP_LOCAL,
                                onChoiceChange = { choices[conflict.key] = it },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    errorMessage = null
                                    try {
                                        val decisions = choices.toMap()
                                        val result = importTransaction(annotationRepository) {
                                            applyReaderDataBackup(
                                                preview = activePreview,
                                                choices = decisions,
                                                annotationRepository = annotationRepository,
                                                bookmarkRepository = bookmarkRepository,
                                                statsRepository = statsRepository,
                                            )
                                        }
                                        preview = null
                                        choices.clear()
                                        val msg = getString(
                                            Res.string.personal_data_import_success,
                                            result.added,
                                            result.updated + if (result.goalUpdated) 1 else 0,
                                            result.keptBoth,
                                            result.keptLocal,
                                        )
                                        statusMessage = msg
                                        onNotifySuccess(msg)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        preview = null
                                        choices.clear()
                                        val msg = if (e is StaleReaderPreviewException) {
                                            getString(Res.string.personal_data_preview_changed)
                                        } else {
                                            getString(Res.string.personal_data_import_failed, e.message ?: "error")
                                        }
                                        errorMessage = msg
                                        onNotifyError(msg)
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("backup-apply-import-btn"),
                        ) {
                            Text(stringResource(Res.string.personal_data_apply_import))
                        }
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                preview = null
                                choices.clear()
                            },
                        ) {
                            Text(stringResource(Res.string.personal_data_cancel_import))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupConflictCard(
    conflict: BackupConflictItem,
    choice: BackupConflictChoice,
    onChoiceChange: (BackupConflictChoice) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("backup-conflict-${conflict.key.id}"),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val title = if (conflict.key.type == BackupItemType.GOAL) {
                stringResource(Res.string.stats_edit_goal_title)
            } else {
                conflict.bookTitle
            }
            Text(
                text = if (title.isNotBlank()) "$title · ${conflict.summary}" else conflict.summary,
                style = MaterialTheme.typography.titleSmall,
            )
            if (conflict.isTombstoneConflict) {
                Text(
                    text = stringResource(Res.string.personal_data_tombstone_conflict),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = stringResource(Res.string.personal_data_local_label, conflict.localSummary),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = stringResource(Res.string.personal_data_imported_label, conflict.importedSummary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = choice == BackupConflictChoice.KEEP_LOCAL,
                    onClick = { onChoiceChange(BackupConflictChoice.KEEP_LOCAL) },
                    label = { Text(stringResource(Res.string.personal_data_choice_keep_local), maxLines = 1, softWrap = false) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = choice == BackupConflictChoice.USE_IMPORTED,
                    onClick = { onChoiceChange(BackupConflictChoice.USE_IMPORTED) },
                    label = { Text(stringResource(Res.string.personal_data_choice_use_imported), maxLines = 1, softWrap = false) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                if (conflict.key.type != BackupItemType.GOAL) {
                    FilterChip(
                        selected = choice == BackupConflictChoice.KEEP_BOTH,
                        onClick = { onChoiceChange(BackupConflictChoice.KEEP_BOTH) },
                        label = { Text(stringResource(Res.string.personal_data_choice_keep_both), maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

package snd.komelia.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_highlights_unit
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_notes_count
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_summary_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_goal_met
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_goal_met_streak
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_goal_target
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_hours_minutes
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_minutes_unit
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_streak_days
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_summary_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_title
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.book.parseAnnotationColor
import kotlin.math.roundToInt

private val SHORTCUT_CARD_SHAPE = RoundedCornerShape(20.dp)
private val SHORTCUT_BADGE_SHAPE = RoundedCornerShape(8.dp)
private val SHORTCUT_QUOTE_SHAPE = RoundedCornerShape(10.dp)
private val SHORTCUT_STRIPE_SHAPE = RoundedCornerShape(999.dp)
private val SHORTCUT_CARD_SPACING = 12.dp
private val SHORTCUT_CARD_MIN_HEIGHT = 118.dp
private val SHORTCUT_BADGE_SIZE = 24.dp
private val SHORTCUT_RING_SIZE = 44.dp
private val SHORTCUT_RING_STROKE = 4.5.dp
private val SHORTCUT_AMBER_ACCENT = Color(0xFFD97706)
private val SHORTCUT_EMERALD_SUCCESS = Color(0xFF10B981)
private val WHITESPACE_REGEX = Regex("\\s+")

@Composable
internal fun HomeReadingShortcutsRow(
    notesCount: Int,
    annotatedNotesCount: Int,
    latestHighlightText: String?,
    latestHighlightColor: String?,
    onOpenNotesHub: (() -> Unit)?,
    todayReadingMinutes: Int,
    dailyGoalMinutes: Int,
    readingStreakDays: Int,
    onOpenReadingStats: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(SHORTCUT_CARD_SPACING),
    ) {
        if (onOpenNotesHub != null) {
            HomeNotesHubCard(
                notesCount = notesCount,
                annotatedNotesCount = annotatedNotesCount,
                latestHighlightText = latestHighlightText,
                latestHighlightColor = latestHighlightColor,
                onClick = onOpenNotesHub,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("home-notes-hub-card"),
            )
        }
        if (onOpenReadingStats != null) {
            HomeReadingStatsCard(
                todayReadingMinutes = todayReadingMinutes,
                dailyGoalMinutes = dailyGoalMinutes,
                streakDays = readingStreakDays,
                onClick = onOpenReadingStats,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("home-reading-stats-card"),
            )
        }
    }
}

@Composable
private fun HomeNotesHubCard(
    notesCount: Int,
    annotatedNotesCount: Int,
    latestHighlightText: String?,
    latestHighlightColor: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sanitizedQuote = latestHighlightText
        ?.trim()
        ?.replace(WHITESPACE_REGEX, " ")
        ?.takeIf { it.isNotEmpty() }

    Surface(
        onClick = onClick,
        shape = SHORTCUT_CARD_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier.heightIn(min = SHORTCUT_CARD_MIN_HEIGHT),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShortcutCardHeader(
                title = stringResource(Res.string.home_notes_hub_title),
                icon = Icons.Rounded.BookmarkAdded,
                tint = SHORTCUT_AMBER_ACCENT,
                badgeColor = SHORTCUT_AMBER_ACCENT.copy(alpha = 0.14f),
            )

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = notesCount.toString(),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(Res.string.home_notes_hub_highlights_unit),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                if (annotatedNotesCount > 0) {
                    Text(
                        text = stringResource(Res.string.home_notes_hub_notes_count, annotatedNotesCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = SHORTCUT_QUOTE_SHAPE,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (sanitizedQuote != null) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(16.dp)
                                .clip(SHORTCUT_STRIPE_SHAPE)
                                .background(parseAnnotationColor(latestHighlightColor.orEmpty())),
                        )
                        Text(
                            text = sanitizedQuote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.home_notes_hub_summary_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeReadingStatsCard(
    todayReadingMinutes: Int,
    dailyGoalMinutes: Int,
    streakDays: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeMinutes = todayReadingMinutes.coerceAtLeast(0)
    val safeGoal = dailyGoalMinutes.coerceAtLeast(0)
    val hasGoal = safeGoal > 0
    val goalMet = hasGoal && safeMinutes >= safeGoal
    val rawProgress = if (hasGoal) {
        (safeMinutes.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val statusText = when {
        goalMet && streakDays > 0 ->
            stringResource(Res.string.home_reading_stats_goal_met_streak, streakDays)
        goalMet ->
            stringResource(Res.string.home_reading_stats_goal_met)
        hasGoal ->
            stringResource(Res.string.home_reading_stats_goal_target, safeGoal)
        streakDays > 0 ->
            stringResource(Res.string.home_reading_stats_streak_days, streakDays)
        else ->
            stringResource(Res.string.home_reading_stats_summary_empty)
    }

    Surface(
        onClick = onClick,
        shape = SHORTCUT_CARD_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier.heightIn(min = SHORTCUT_CARD_MIN_HEIGHT),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShortcutCardHeader(
                title = stringResource(Res.string.home_reading_stats_title),
                icon = Icons.Rounded.BarChart,
                tint = MaterialTheme.colorScheme.primary,
                badgeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            )

            Spacer(Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReadingGoalRing(
                    progress = rawProgress,
                    hasGoal = hasGoal,
                    goalMet = goalMet,
                    hasActivity = safeMinutes > 0,
                )

                Column(modifier = Modifier.weight(1f)) {
                    if (safeMinutes >= 60) {
                        val hours = safeMinutes / 60
                        val remainingMinutes = safeMinutes % 60
                        Text(
                            text = stringResource(
                                Res.string.home_reading_stats_hours_minutes,
                                hours,
                                remainingMinutes,
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = safeMinutes.toString(),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = stringResource(Res.string.home_reading_stats_minutes_unit),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 3.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (goalMet) SHORTCUT_EMERALD_SUCCESS else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShortcutCardHeader(
    title: String,
    icon: ImageVector,
    tint: Color,
    badgeColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(SHORTCUT_BADGE_SIZE)
                .clip(SHORTCUT_BADGE_SHAPE)
                .background(badgeColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = tint,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun ReadingGoalRing(
    progress: Float,
    hasGoal: Boolean,
    goalMet: Boolean,
    hasActivity: Boolean,
) {
    val trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val arcColor = if (goalMet) SHORTCUT_EMERALD_SUCCESS else MaterialTheme.colorScheme.primary
    val clampedProgress = progress.coerceIn(0f, 1f)
    val percent = (clampedProgress * 100f).roundToInt()

    Box(
        modifier = Modifier.size(SHORTCUT_RING_SIZE),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = SHORTCUT_RING_STROKE.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (hasGoal && clampedProgress > 0f) {
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clampedProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        when {
            goalMet -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = SHORTCUT_EMERALD_SUCCESS,
            )
            hasGoal && hasActivity -> Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            else -> Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
            )
        }
    }
}

package com.pranaflow.abhyas.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.data.models.SessionRecord
import com.pranaflow.abhyas.ui.state.AbhyasUiState
import com.pranaflow.abhyas.ui.state.DayMinutesBar
import com.pranaflow.abhyas.ui.theme.AbhyasColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ProgressScreen(
    state: AbhyasUiState,
    onShiftMonth: (Long) -> Unit,
    onOpenPreferences: () -> Unit,
) {
    val progress = state.progress
    val today = LocalDate.now()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AbhyasColors.Canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // 1. Editorial Header + Single Quiet Gear Icon
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.progress_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = AbhyasColors.InkPrimary,
                )
                Surface(
                    color = AbhyasColors.SurfaceCard,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AbhyasColors.Hairline),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenPreferences),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.label_preferences),
                            tint = AbhyasColors.InkSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        // 2. Clean 3-Column Summary Metric Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val timeValue = if (progress.totalMinutes >= 60) {
                        "${"%.1f".format(progress.totalMinutes / 60.0)}h"
                    } else {
                        "${progress.totalMinutes}m"
                    }
                    MetricColumn(
                        value = timeValue,
                        label = stringResource(R.string.label_total_time),
                        accentSuffix = false,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(AbhyasColors.Hairline),
                    )
                    MetricColumn(
                        value = "${progress.totalSessions}",
                        label = stringResource(R.string.label_sessions),
                        accentSuffix = false,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(AbhyasColors.Hairline),
                    )
                    MetricColumn(
                        value = "${progress.rhythmDays}",
                        suffix = if (progress.rhythmDays == 1) " day" else " days",
                        label = stringResource(R.string.label_rhythm),
                        accentSuffix = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)
            }
        }

        // 3. Monthly Dot-Matrix Consistency Calendar (Zero Red Guilt Marks)
        item {
            MonthlyDotCalendarCard(
                month = progress.displayedMonth,
                today = today,
                practicedEpochDays = progress.practicedEpochDays,
                onPrevMonth = { onShiftMonth(-1) },
                onNextMonth = { onShiftMonth(1) },
            )
        }

        // 4. This Week Thin Vertical Bar Card
        item {
            WeeklyRhythmCard(
                bars = progress.weeklyBars,
                weeklyTotalMinutes = progress.weeklyTotalMinutes,
                weeklyAvgMinutes = progress.weeklyAverageMinutes,
            )
        }

        // 5. Recent Practice Hairline-Divided List
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.label_recent_practice),
                    style = MaterialTheme.typography.headlineSmall,
                    color = AbhyasColors.InkPrimary,
                )

                if (progress.recentSessions.isEmpty()) {
                    Surface(
                        color = AbhyasColors.SurfaceCard,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, AbhyasColors.Hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.label_empty_sessions),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbhyasColors.InkSecondary,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        progress.recentSessions.take(6).forEachIndexed { idx, session ->
                            RecentSessionRow(session = session, today = today)
                            if (idx < progress.recentSessions.take(6).lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(
    value: String,
    label: String,
    accentSuffix: Boolean,
    modifier: Modifier = Modifier,
    suffix: String = "",
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = AbhyasColors.InkPrimary,
            )
            if (suffix.isNotEmpty()) {
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (accentSuffix) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = AbhyasColors.InkSecondary,
        )
    }
}

@Composable
private fun MonthlyDotCalendarCard(
    month: YearMonth,
    today: LocalDate,
    practicedEpochDays: Set<Long>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    val monthName = month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val firstDay = month.atDay(1)
    val leadingBlanks = (firstDay.dayOfWeek.value - 1).coerceIn(0, 6) // Monday = 0
    val daysInMonth = month.lengthOfMonth()
    val cells = List(leadingBlanks) { null } + (1..daysInMonth).map { month.atDay(it) }
    val rows = cells.chunked(7)
    val practicedThisMonth = (1..daysInMonth).count { month.atDay(it).toEpochDay() in practicedEpochDays }

    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Month + Year + Arrows
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = monthName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AbhyasColors.InkPrimary,
                    )
                    Text(
                        text = "${month.year}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AbhyasColors.InkSecondary,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Previous month",
                            tint = AbhyasColors.InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Next month",
                            tint = AbhyasColors.InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Weekday labels M..S
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        color = AbhyasColors.InkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Dot Matrix Grid
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (col in 0 until 7) {
                            val date = week.getOrNull(col)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(22.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (date != null) {
                                    val practiced = date.toEpochDay() in practicedEpochDays
                                    val isToday = date == today
                                    if (isToday) {
                                        Surface(
                                            color = Color.Transparent,
                                            shape = CircleShape,
                                            border = BorderStroke(1.2.dp, AbhyasColors.AccentSandalwood),
                                            modifier = Modifier.size(20.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (practiced) AbhyasColors.AccentSandalwood
                                                            else AbhyasColors.AccentSandalwood.copy(alpha = 0.45f),
                                                        ),
                                                )
                                            }
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(if (practiced) 7.dp else 5.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (practiced) AbhyasColors.AccentSandalwood
                                                    else Color.White.copy(alpha = 0.08f),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(AbhyasColors.AccentSandalwood),
                )
                Text(
                    text = "$practicedThisMonth days present",
                    style = MaterialTheme.typography.bodySmall,
                    color = AbhyasColors.InkSecondary,
                )
            }
        }
    }
}

@Composable
private fun WeeklyRhythmCard(
    bars: List<DayMinutesBar>,
    weeklyTotalMinutes: Int,
    weeklyAvgMinutes: Int,
) {
    val maxMins = (bars.maxOfOrNull { it.minutes } ?: 20).coerceAtLeast(15)
    val totalFormatted = if (weeklyTotalMinutes >= 60) {
        val h = weeklyTotalMinutes / 60
        val m = weeklyTotalMinutes % 60
        if (m > 0) "${h}h ${m}m" else "${h}h"
    } else {
        "${weeklyTotalMinutes}m"
    }

    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.label_this_week),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AbhyasColors.InkPrimary,
                    )
                    Text(
                        text = "Average $weeklyAvgMinutes min / day",
                        style = MaterialTheme.typography.bodySmall,
                        color = AbhyasColors.InkSecondary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = totalFormatted,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AbhyasColors.AccentSandalwood,
                    )
                    Text(
                        text = "TOTAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = AbhyasColors.InkMuted,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEach { bar ->
                    val frac = if (bar.minutes == 0) 0.08f else (bar.minutes.toFloat() / maxMins.toFloat()).coerceIn(0.18f, 1f)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(68.dp),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height((64f * frac).dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        when {
                                            bar.minutes == 0 -> Color.White.copy(alpha = 0.08f)
                                            bar.isToday -> AbhyasColors.AccentSandalwood
                                            else -> AbhyasColors.AccentSandalwood.copy(alpha = 0.65f)
                                        },
                                    ),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = bar.dayInitial,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (bar.isToday) AbhyasColors.InkPrimary else AbhyasColors.InkMuted,
                            fontWeight = if (bar.isToday) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSessionRow(
    session: SessionRecord,
    today: LocalDate,
) {
    val mins = (session.durationSeconds / 60).coerceAtLeast(1)
    val dateLabel = formatSessionWhen(session, today)
    val feelingLabel = session.checkinRating.replaceFirstChar { it.uppercaseChar() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = session.practiceName,
                style = MaterialTheme.typography.titleMedium,
                color = AbhyasColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.bodySmall,
                color = AbhyasColors.InkSecondary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "${mins}m",
                style = MaterialTheme.typography.labelLarge,
                color = AbhyasColors.InkPrimary,
            )
            Text(
                text = feelingLabel,
                style = MaterialTheme.typography.bodySmall,
                color = AbhyasColors.AccentSandalwood,
            )
        }
    }
}

private fun formatSessionWhen(session: SessionRecord, today: LocalDate): String {
    val sessionDate = LocalDate.ofEpochDay(session.epochDay)
    val timeStr = runCatching {
        Instant.parse(session.timestampIso)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    }.getOrNull()

    val dayPart = when (sessionDate) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> sessionDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
    }
    return if (timeStr != null) "$dayPart · $timeStr" else dayPart
}

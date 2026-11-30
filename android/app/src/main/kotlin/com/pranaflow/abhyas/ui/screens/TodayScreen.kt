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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.engine.player.CycleStepItem
import com.pranaflow.abhyas.ui.components.AlabasterPrimaryButton
import com.pranaflow.abhyas.ui.components.PillSegmentedControl
import com.pranaflow.abhyas.ui.components.shortLabel
import com.pranaflow.abhyas.ui.state.AbhyasUiState
import com.pranaflow.abhyas.ui.state.CircuitSlot
import com.pranaflow.abhyas.ui.state.GuidanceMode
import com.pranaflow.abhyas.ui.theme.AbhyasColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    state: AbhyasUiState,
    onSelectSlot: (CircuitSlot) -> Unit,
    onBeginCircuit: (CircuitSlot) -> Unit,
    onEditCircuit: (CircuitSlot) -> Unit,
) {
    if (state.isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AbhyasColors.Canvas),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = AbhyasColors.AccentSandalwood, strokeWidth = 2.dp)
        }
        return
    }

    val todayFormatted = remember {
        LocalDate.now()
            .format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH))
            .uppercase(Locale.ENGLISH)
    }

    val activeSlot = state.selectedCircuitSlot
    val isMorning = activeSlot == CircuitSlot.MORNING
    val activeSteps = state.activeCircuitSteps
    val totalMinutes = (activeSteps.sumOf { it.durationSeconds } / 60).coerceAtLeast(1)

    val otherSlot = if (isMorning) CircuitSlot.NIGHT else CircuitSlot.MORNING
    val otherSteps = if (otherSlot == CircuitSlot.MORNING) state.morningCircuit else state.nightCircuit
    val otherMinutes = (otherSteps.sumOf { it.durationSeconds } / 60).coerceAtLeast(1)

    val audioSummary = summarizeCircuitAudio(activeSteps, state.audioPreferences.soundPalette.shortLabel())

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AbhyasColors.Canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // 1. Pure editorial date + greeting (zero chrome, zero avatars)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = todayFormatted,
                    style = MaterialTheme.typography.labelSmall,
                    color = AbhyasColors.InkSecondary,
                )
                Text(
                    text = if (isMorning) "Good morning" else "Good evening",
                    style = MaterialTheme.typography.headlineLarge,
                    color = AbhyasColors.InkPrimary,
                )
            }
        }

        // 2. Morning | Night full-pill toggle
        item {
            PillSegmentedControl(
                options = listOf(
                    Triple(CircuitSlot.MORNING, stringResource(R.string.label_morning), Icons.Outlined.WbSunny),
                    Triple(CircuitSlot.NIGHT, stringResource(R.string.label_night), Icons.Outlined.DarkMode),
                ),
                selected = activeSlot,
                onSelect = onSelectSlot,
            )
        }

        // 3. Centerpiece Circuit Hero Card
        item {
            Surface(
                color = AbhyasColors.SurfaceCard,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, AbhyasColors.Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    AbhyasColors.AccentSandalwood.copy(alpha = 0.06f),
                                    Color.Transparent,
                                ),
                                startY = 0f,
                                endY = 260f,
                            ),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        // Header row + quiet Edit pill
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isMorning) {
                                        stringResource(R.string.label_morning_circuit)
                                    } else {
                                        stringResource(R.string.label_night_circuit)
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = AbhyasColors.InkPrimary,
                                )

                                Surface(
                                    color = AbhyasColors.SurfaceElevated,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, AbhyasColors.Hairline),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onEditCircuit(activeSlot) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = stringResource(R.string.action_edit),
                                            tint = AbhyasColors.InkSecondary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.action_edit),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = AbhyasColors.InkSecondary,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "${activeSteps.size} exercises · $totalMinutes min · $audioSummary",
                                style = MaterialTheme.typography.bodySmall,
                                color = AbhyasColors.InkSecondary,
                            )
                        }

                        // Hairline-divided circuit steps (zero truncation)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            activeSteps.forEachIndexed { idx, step ->
                                CircuitPreviewRow(
                                    index = idx + 1,
                                    step = step,
                                )
                                if (idx < activeSteps.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = AbhyasColors.Hairline,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Warm Alabaster full-pill Begin CTA
                        AlabasterPrimaryButton(
                            text = stringResource(R.string.action_begin_circuit),
                            showPlayIcon = true,
                            onClick = { onBeginCircuit(activeSlot) },
                        )
                    }
                }
            }
        }

        // 4. Quiet secondary preview pill for opposite circuit
        item {
            Surface(
                color = AbhyasColors.SurfaceCard,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, AbhyasColors.Hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelectSlot(otherSlot) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (otherSlot == CircuitSlot.NIGHT) Icons.Outlined.DarkMode else Icons.Outlined.WbSunny,
                            contentDescription = null,
                            tint = AbhyasColors.InkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (otherSlot == CircuitSlot.NIGHT) "Tonight" else "Morning",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbhyasColors.InkSecondary,
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbhyasColors.InkMuted,
                        )
                        Text(
                            text = if (otherSlot == CircuitSlot.NIGHT) "Night Circuit" else "Morning Circuit",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbhyasColors.InkPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "·  $otherMinutes min",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbhyasColors.InkSecondary,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = AbhyasColors.InkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CircuitPreviewRow(
    index: Int,
    step: CycleStepItem,
) {
    val mins = (step.durationSeconds / 60).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "%02d".format(index),
            style = MaterialTheme.typography.labelMedium,
            color = AbhyasColors.AccentSandalwood,
            modifier = Modifier.width(30.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.titleMedium,
                color = AbhyasColors.InkPrimary,
            )
            Text(
                text = step.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AbhyasColors.InkSecondary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "${mins}m",
            style = MaterialTheme.typography.labelMedium,
            color = AbhyasColors.InkSecondary,
        )
    }
}

private fun summarizeCircuitAudio(steps: List<CycleStepItem>, defaultTone: String): String {
    val modes = steps.map { GuidanceMode.fromKey(it.guidanceMode) }.toSet()
    return when {
        GuidanceMode.VOICE_AND_SOUND in modes -> "Voice & $defaultTone"
        GuidanceMode.SOUND_ONLY in modes -> defaultTone
        else -> "Silent"
    }
}

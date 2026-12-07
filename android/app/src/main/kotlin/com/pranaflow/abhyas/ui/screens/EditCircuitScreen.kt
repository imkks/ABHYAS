package com.pranaflow.abhyas.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.engine.player.CycleStepItem
import com.pranaflow.abhyas.engine.player.SoundPalette
import com.pranaflow.abhyas.ui.components.AlabasterPrimaryButton
import com.pranaflow.abhyas.ui.components.ExerciseGlyphIcon
import com.pranaflow.abhyas.ui.components.PillSegmentedControl
import com.pranaflow.abhyas.ui.components.shortLabel
import com.pranaflow.abhyas.ui.state.AbhyasUiState
import com.pranaflow.abhyas.ui.state.CircuitSlot
import com.pranaflow.abhyas.ui.state.ExerciseConfigModel
import com.pranaflow.abhyas.ui.state.ExploreCategory
import com.pranaflow.abhyas.ui.state.GuidanceMode
import com.pranaflow.abhyas.ui.theme.AbhyasColors

@Composable
fun EditCircuitScreen(
    state: AbhyasUiState,
    onClose: () -> Unit,
    onSelectSlot: (CircuitSlot) -> Unit,
    onResetToDefault: () -> Unit,
    onMoveStep: (index: Int, delta: Int) -> Unit,
    onAdjustStepDuration: (index: Int, deltaMinutes: Int) -> Unit = { _, _ -> },
    onRemoveStep: (index: Int) -> Unit,
    onConfigureStep: (index: Int) -> Unit,
    onAddExercise: (exerciseId: String) -> Unit,
    onSaveCircuit: () -> Unit,
) {
    var showAddPicker by remember { mutableStateOf(false) }
    val editor = state.editor
    val isMorning = editor.slot == CircuitSlot.MORNING

    Scaffold(
        containerColor = AbhyasColors.Canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AbhyasColors.Canvas)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = AbhyasColors.InkSecondary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.action_edit_circuit),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AbhyasColors.InkPrimary,
                    )
                    Text(
                        text = stringResource(R.string.action_reset),
                        style = MaterialTheme.typography.labelLarge,
                        color = AbhyasColors.InkSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetToDefault)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AbhyasColors.Canvas)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                AlabasterPrimaryButton(
                    text = if (isMorning) {
                        stringResource(R.string.action_save_morning_circuit)
                    } else {
                        stringResource(R.string.action_save_night_circuit)
                    },
                    onClick = onSaveCircuit,
                    enabled = editor.draftSteps.isNotEmpty(),
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PillSegmentedControl(
                        options = listOf(
                            Triple(CircuitSlot.MORNING, stringResource(R.string.label_morning), Icons.Outlined.WbSunny),
                            Triple(CircuitSlot.NIGHT, stringResource(R.string.label_night), Icons.Outlined.DarkMode),
                        ),
                        selected = editor.slot,
                        onSelect = onSelectSlot,
                    )

                    Text(
                        text = "${editor.draftSteps.size} exercises  ·  ${editor.totalMinutes} min total  ·  10s calm transition",
                        style = MaterialTheme.typography.bodySmall,
                        color = AbhyasColors.InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            itemsIndexed(editor.draftSteps) { index, step ->
                EditableStepCard(
                    step = step,
                    canMoveUp = index > 0,
                    canMoveDown = index < editor.draftSteps.lastIndex,
                    canDelete = editor.draftSteps.size > 1,
                    onMoveUp = { onMoveStep(index, -1) },
                    onMoveDown = { onMoveStep(index, 1) },
                    onAdjustDuration = { delta -> onAdjustStepDuration(index, delta) },
                    onConfigure = { onConfigureStep(index) },
                    onRemove = { onRemoveStep(index) },
                )
            }

            item {
                Spacer(modifier = Modifier.height(2.dp))
                DashedAddExerciseButton(onClick = { showAddPicker = true })
            }
        }
    }

    if (showAddPicker) {
        AddExercisePickerDialog(
            pranayama = state.pranayamaExercises,
            dhyan = state.dhyanExercises,
            onSelect = { id ->
                onAddExercise(id)
                showAddPicker = false
            },
            onDismiss = { showAddPicker = false },
        )
    }
}

@Composable
private fun EditableStepCard(
    step: CycleStepItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDelete: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onAdjustDuration: (Int) -> Unit,
    onConfigure: () -> Unit,
    onRemove: () -> Unit,
) {
    val isCycleDriven = step.id in ExerciseConfigModel.CYCLE_DRIVEN_IDS
    val mins = ((step.durationSeconds + 30) / 60).coerceAtLeast(1)
    val roundsVal = (step.rounds ?: 3).coerceAtLeast(1)
    val (minRounds, maxRounds) = when (step.id) {
        "kapalbhati", "trataka" -> 1 to 6
        "bhastrika" -> 2 to 6
        "bhramari" -> 3 to 15
        "sheetali" -> 6 to 24
        "ujjayi" -> 5 to 20
        else -> 4 to 20
    }
    val canDecrease = if (isCycleDriven) roundsVal > minRounds else mins > 1
    val canIncrease = if (isCycleDriven) roundsVal < maxRounds else mins < 60
    val pillLabel = if (isCycleDriven) "${roundsVal}×" else "${mins}m"

    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onConfigure),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Subtle vertical reorder arrows (clean, reliable single-tap reorder)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = "Move up",
                        tint = if (canMoveUp) AbhyasColors.InkSecondary else AbhyasColors.InkMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Move down",
                        tint = if (canMoveDown) AbhyasColors.InkSecondary else AbhyasColors.InkMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = AbhyasColors.InkPrimary,
                )
                Text(
                    text = step.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AbhyasColors.InkSecondary,
                )
            }

            // Inline 1-tap duration/rounds stepper
            Surface(
                color = AbhyasColors.SurfaceElevated,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AbhyasColors.Hairline),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (canDecrease) AbhyasColors.InkPrimary else AbhyasColors.InkMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = canDecrease) { onAdjustDuration(-1) }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = AbhyasColors.AccentSandalwood,
                    )
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (canIncrease) AbhyasColors.InkPrimary else AbhyasColors.InkMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = canIncrease) { onAdjustDuration(1) }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                }
            }

            IconButton(
                onClick = onRemove,
                enabled = canDelete,
            ) {
                Icon(
                    imageVector = Icons.Outlined.RemoveCircleOutline,
                    contentDescription = "Remove ${step.title}",
                    tint = if (canDelete) AbhyasColors.InkSecondary else AbhyasColors.InkMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun DashedAddExerciseButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = AbhyasColors.HairlineGold,
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = AbhyasColors.AccentSandalwood,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.action_add_exercise),
                style = MaterialTheme.typography.labelLarge,
                color = AbhyasColors.AccentSandalwood,
            )
        }
    }
}

@Composable
private fun AddExercisePickerDialog(
    pranayama: List<ExerciseConfigModel>,
    dhyan: List<ExerciseConfigModel>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var category by remember { mutableStateOf(ExploreCategory.PRANAYAMA) }
    val items = if (category == ExploreCategory.PRANAYAMA) pranayama else dhyan

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = AbhyasColors.SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.action_add_exercise),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AbhyasColors.InkPrimary,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = AbhyasColors.InkSecondary)
                    }
                }

                PillSegmentedControl(
                    options = listOf(
                        Triple(ExploreCategory.PRANAYAMA, stringResource(R.string.label_pranayama), null),
                        Triple(ExploreCategory.DHYAN, stringResource(R.string.label_dhyan), null),
                    ),
                    selected = category,
                    onSelect = { category = it },
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items.forEach { ex ->
                        Surface(
                            color = AbhyasColors.SurfaceElevated,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, AbhyasColors.Hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelect(ex.id) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ExerciseGlyphIcon(exerciseId = ex.id)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ex.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AbhyasColors.InkPrimary,
                                    )
                                    Text(
                                        text = ex.essence,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AbhyasColors.InkSecondary,
                                    )
                                }
                                Text(
                                    text = "+ ${ex.durationMinutes}m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AbhyasColors.AccentSandalwood,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun resolveStepAudioTag(step: CycleStepItem): String {
    val mode = GuidanceMode.fromKey(step.guidanceMode)
    return when (mode) {
        GuidanceMode.VOICE_AND_SOUND -> "Voice"
        GuidanceMode.SILENT -> "Silent"
        GuidanceMode.SOUND_ONLY -> {
            val palette = SoundPalette.entries.firstOrNull { it.name.equals(step.soundPalette, ignoreCase = true) }
                ?: SoundPalette.SINGING_BOWL
            palette.shortLabel()
        }
    }
}

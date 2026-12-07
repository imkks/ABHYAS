package com.pranaflow.abhyas.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.data.models.CustomMantra
import com.pranaflow.abhyas.engine.meditation.BreathAnchor
import com.pranaflow.abhyas.engine.player.SoundPalette
import com.pranaflow.abhyas.ui.components.AlabasterPrimaryButton
import com.pranaflow.abhyas.ui.components.PillSegmentedControl
import com.pranaflow.abhyas.ui.components.fullLabel
import com.pranaflow.abhyas.ui.components.shortLabel
import com.pranaflow.abhyas.ui.state.ConfigTarget
import com.pranaflow.abhyas.ui.state.ExerciseConfigModel
import com.pranaflow.abhyas.ui.state.GuidanceMode
import com.pranaflow.abhyas.ui.theme.AbhyasColors

@Composable
fun ExerciseConfigScreen(
    target: ConfigTarget,
    mantras: List<CustomMantra>,
    downloadedNidraDurations: Set<Int> = emptySet(),
    onBack: () -> Unit,
    onAddCustomMantra: (name: String, text: String) -> Unit,
    onConfirm: (ExerciseConfigModel) -> Unit,
) {
    val initial = when (target) {
        is ConfigTarget.StandaloneExercise -> target.exercise
        is ConfigTarget.CircuitStep -> target.exercise
    }
    val isCircuitStep = target is ConfigTarget.CircuitStep

    var durationMinutes by remember(initial) { mutableIntStateOf(initial.durationMinutes) }
    val ratio = remember(initial) {
        mutableStateListOf(
            initial.ratio.getOrElse(0) { 4 },
            initial.ratio.getOrElse(1) { 0 },
            initial.ratio.getOrElse(2) { 4 },
            initial.ratio.getOrElse(3) { 0 },
        )
    }
    var strokes by remember(initial) { mutableIntStateOf(initial.strokesPerRound) }
    var rounds by remember(initial) { mutableIntStateOf(initial.rounds) }
    var strokePaceBpm by remember(initial) { mutableIntStateOf(initial.strokePaceBpm) }
    var mudra by remember(initial) { mutableStateOf(initial.mudra) }
    var styleOption by remember(initial) { mutableStateOf(initial.styleOption) }
    var breathAnchor by remember(initial) { mutableStateOf(initial.breathAnchor) }
    var mantraId by remember(initial) { mutableStateOf(initial.mantraId) }
    var japaChantMode by remember(initial) { mutableStateOf(initial.japaChantMode) }
    var malaBeads by remember(initial) { mutableIntStateOf(initial.malaTargetBeads) }
    var tratakaOpenSec by remember(initial) { mutableIntStateOf(initial.tratakaOpenSeconds) }
    var tratakaClosedSec by remember(initial) { mutableIntStateOf(initial.tratakaClosedSeconds) }
    var antarMounaStages by remember(initial) { mutableIntStateOf(initial.antarMounaStages) }
    var guidanceMode by remember(initial) { mutableStateOf(initial.guidanceMode) }
    var soundPalette by remember(initial) { mutableStateOf(initial.soundPalette) }
    var hapticsEnabled by remember(initial) { mutableStateOf(initial.hapticsEnabled) }

    var showInfoTip by remember { mutableStateOf(false) }
    var showAddMantraDialog by remember { mutableStateOf(false) }

    val durationOptions = when (initial.id) {
        "yoga_nidra" -> listOf(10, 20, 30, 45)
        else -> listOf(5, 8, 10, 15, 20)
    }

    fun buildUpdated(): ExerciseConfigModel = initial.copy(
        durationMinutes = durationMinutes,
        ratio = ratio.toList(),
        strokesPerRound = strokes,
        rounds = rounds,
        strokePaceBpm = strokePaceBpm,
        mudra = mudra,
        styleOption = styleOption,
        breathAnchor = breathAnchor,
        mantraId = mantraId,
        japaChantMode = japaChantMode,
        malaTargetBeads = malaBeads,
        tratakaOpenSeconds = tratakaOpenSec,
        tratakaClosedSeconds = tratakaClosedSec,
        antarMounaStages = antarMounaStages,
        guidanceMode = guidanceMode,
        soundPalette = soundPalette,
        hapticsEnabled = hapticsEnabled,
    )

    val livePreview = buildUpdated()
    val liveDurationLabel = livePreview.formattedDuration()

    Scaffold(
        containerColor = AbhyasColors.Canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AbhyasColors.Canvas)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = AbhyasColors.InkSecondary,
                    )
                }
                Text(
                    text = stringResource(R.string.label_practice_setup),
                    style = MaterialTheme.typography.labelSmall,
                    color = AbhyasColors.InkSecondary,
                )
                IconButton(onClick = { showInfoTip = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Technique tip",
                        tint = AbhyasColors.InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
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
                val ctaLabel = if (isCircuitStep) {
                    "${stringResource(R.string.action_apply_step)}  ·  $liveDurationLabel"
                } else {
                    "${stringResource(R.string.action_begin_practice)}  ·  $liveDurationLabel"
                }
                AlabasterPrimaryButton(
                    text = ctaLabel,
                    onClick = { onConfirm(buildUpdated()) },
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Editorial Title & 1-line Essence
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = initial.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = AbhyasColors.InkPrimary,
                    )
                    Text(
                        text = initial.essence,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AbhyasColors.InkSecondary,
                    )
                }
            }

            // 2. Duration Pills (Time-Driven Dhyan) OR Live Synced Session Estimate (Cycle-Driven Practices)
            item {
                if (initial.isCycleDriven) {
                    Surface(
                        color = AbhyasColors.SurfaceCard,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, AbhyasColors.Hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.label_duration),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AbhyasColors.InkSecondary,
                                )
                                Text(
                                    text = livePreview.stepConfigSummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AbhyasColors.InkSecondary,
                                )
                            }
                            Text(
                                text = liveDurationLabel,
                                style = MaterialTheme.typography.headlineSmall,
                                color = AbhyasColors.AccentSandalwood,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.label_duration),
                                style = MaterialTheme.typography.labelSmall,
                                color = AbhyasColors.InkSecondary,
                            )
                            Text(
                                text = "Recommended: ${initial.durationMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = AbhyasColors.InkSecondary,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            durationOptions.forEach { mins ->
                                val selected = durationMinutes == mins
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { durationMinutes = mins },
                                    color = if (selected) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceCard,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) AbhyasColors.AccentSandalwood else AbhyasColors.Hairline,
                                    ),
                                ) {
                                    Text(
                                        text = "${mins}m",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                            }
                        }
                        if (initial.id == "yoga_nidra") {
                            val isSaved = durationMinutes in downloadedNidraDurations
                            Text(
                                text = if (isSaved) {
                                    "${durationMinutes}m track saved offline on this device"
                                } else {
                                    "${durationMinutes}m track downloads once on first play and is saved offline"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSaved) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                            )
                        } else if (initial.id == "naam_jaap" && malaBeads > 0) {
                            Text(
                                text = "Session timer · Meru bell chimes at every $malaBeads beads",
                                style = MaterialTheme.typography.bodySmall,
                                color = AbhyasColors.InkSecondary,
                            )
                        }
                    }
                }
            }

            // 3. Context-Specific Parameter Card
            item {
                when (initial.id) {
                    "nadi_shodhana" -> BreathRhythmCard(
                        ratio = ratio,
                        rounds = rounds,
                        onPresetSelected = { preset ->
                            for (i in 0..3) ratio[i] = preset[i]
                        },
                        onChangePhase = { index, delta ->
                            val next = when (index) {
                                0 -> (ratio[0] + delta).coerceIn(2, 16)
                                1 -> (ratio[1] + delta).coerceIn(0, 32)
                                2 -> (ratio[2] + delta).coerceIn(2, 32)
                                else -> (ratio[3] + delta).coerceIn(0, ratio[1])
                            }
                            ratio[index] = next
                            if (index == 1 && ratio[3] > next) {
                                ratio[3] = next
                            }
                        },
                        onRoundsMinus = { if (rounds > 4) rounds-- },
                        onRoundsPlus = { if (rounds < 20) rounds++ },
                    )

                    "kapalbhati" -> ParameterChipCard(
                        sectionLabel = "CLEANSING RHYTHM",
                        row1Label = "Strokes per round",
                        row1Options = listOf(20, 30, 45, 60, 80).map { it to "$it" },
                        row1Selected = strokes,
                        onRow1Select = { strokes = it },
                        row2Label = "Stroke pace",
                        row2Options = listOf(45 to "Slow · 45", 60 to "Steady · 60", 75 to "Brisk · 75"),
                        row2Selected = strokePaceBpm,
                        onRow2Select = { strokePaceBpm = it },
                        stepper1Label = "Empty Hold (Bahir)",
                        stepper1Value = "${ratio[3]}s",
                        onStepper1Minus = { if (ratio[3] >= 5) ratio[3] -= 5 },
                        onStepper1Plus = { if (ratio[3] <= 15) ratio[3] += 5 },
                        stepper2Label = "Rounds",
                        stepper2Value = "$rounds",
                        onStepper2Minus = { if (rounds > 1) rounds-- },
                        onStepper2Plus = { if (rounds < 6) rounds++ },
                    )

                    "ujjayi" -> ParameterChipCard(
                        sectionLabel = "OCEAN PACE",
                        row1Label = "Inhale : Exhale",
                        row1Options = listOf(
                            listOf(4, 0, 4, 0) to "4 : 4",
                            listOf(4, 0, 6, 0) to "4 : 6",
                            listOf(4, 0, 8, 0) to "4 : 8",
                            listOf(5, 0, 5, 0) to "5 : 5",
                        ),
                        row1Selected = listOf(ratio[0], 0, ratio[2], 0),
                        onRow1Select = { p ->
                            ratio[0] = p[0]
                            ratio[2] = p[2]
                        },
                        stepper1Label = "Hold In (Antar)",
                        stepper1Value = "${ratio[1]}s",
                        onStepper1Minus = { if (ratio[1] >= 2) ratio[1] -= 2 },
                        onStepper1Plus = { if (ratio[1] <= 10) ratio[1] += 2 },
                        stepper2Label = "Cycles",
                        stepper2Value = "$rounds",
                        onStepper2Minus = { if (rounds > 5) rounds-- },
                        onStepper2Plus = { if (rounds < 20) rounds++ },
                    )

                    "bhramari" -> ParameterChipCard(
                        sectionLabel = "HUMMING RESONANCE",
                        row1Label = "Hand position",
                        row1Options = listOf("Ear Tragus" to "Ear Tragus", "Shanmukhi Mudra" to "Shanmukhi", "Jnana Mudra" to "Jnana"),
                        row1Selected = mudra,
                        onRow1Select = { mudra = it },
                        stepper1Label = "Hum Length",
                        stepper1Value = "${ratio[2]}s",
                        onStepper1Minus = { if (ratio[2] > 6) ratio[2] -= 2 },
                        onStepper1Plus = { if (ratio[2] < 14) ratio[2] += 2 },
                        stepper2Label = "Hold In (Antar)",
                        stepper2Value = "${ratio[1]}s",
                        onStepper2Minus = { if (ratio[1] > 0) ratio[1]-- },
                        onStepper2Plus = { if (ratio[1] < 8) ratio[1]++ },
                        stepper3Label = "Cycles",
                        stepper3Value = "$rounds",
                        onStepper3Minus = { if (rounds > 3) rounds-- },
                        onStepper3Plus = { if (rounds < 15) rounds++ },
                    )

                    "bhastrika" -> ParameterChipCard(
                        sectionLabel = "BELLOWS PACE",
                        row1Label = "Strokes per round",
                        row1Options = listOf(10, 15, 20, 25, 30).map { it to "$it" },
                        row1Selected = strokes,
                        onRow1Select = { strokes = it },
                        row2Label = "Bellows tempo",
                        row2Options = listOf(30 to "Gentle · 2s", 40 to "Steady · 1.5s", 60 to "Brisk · 1s"),
                        row2Selected = strokePaceBpm,
                        onRow2Select = { strokePaceBpm = it },
                        stepper1Label = "Hold In (Antar)",
                        stepper1Value = "${ratio[1]}s",
                        onStepper1Minus = { if (ratio[1] >= 4) ratio[1] -= 4 },
                        onStepper1Plus = { if (ratio[1] <= 16) ratio[1] += 4 },
                        stepper2Label = "Rounds",
                        stepper2Value = "$rounds",
                        onStepper2Minus = { if (rounds > 2) rounds-- },
                        onStepper2Plus = { if (rounds < 6) rounds++ },
                    )

                    "sheetali" -> ParameterChipCard(
                        sectionLabel = "COOLING METHOD",
                        row1Label = "Technique",
                        row1Options = listOf("Sheetali" to "Sheetali Tongue", "Sheetkari" to "Sheetkari Teeth"),
                        row1Selected = styleOption,
                        onRow1Select = { styleOption = it },
                        stepper1Label = "Exhale Pace",
                        stepper1Value = "${ratio[2]}s",
                        onStepper1Minus = { if (ratio[2] > 4) ratio[2] -= 2 },
                        onStepper1Plus = { if (ratio[2] < 12) ratio[2] += 2 },
                        stepper2Label = "Cycles",
                        stepper2Value = "$rounds",
                        onStepper2Minus = { if (rounds > 6) rounds -= 3 },
                        onStepper2Plus = { if (rounds < 24) rounds += 3 },
                    )

                    "naam_jaap" -> NaamJapaConfigCard(
                        mantras = mantras,
                        selectedMantraId = mantraId,
                        selectedBeads = malaBeads,
                        selectedChantMode = japaChantMode,
                        onSelectMantra = { mantraId = it },
                        onSelectBeads = { malaBeads = it },
                        onSelectChantMode = { japaChantMode = it },
                        onOpenAddMantra = { showAddMantraDialog = true },
                    )

                    "breath_awareness" -> BreathAnchorConfigCard(
                        selectedAnchor = breathAnchor,
                        onSelectAnchor = { breathAnchor = it },
                    )

                    "trataka" -> ParameterChipCard(
                        sectionLabel = "GAZE & AFTERIMAGE",
                        row1Label = "Open-eye gaze",
                        row1Options = listOf(30 to "30s", 60 to "60s", 90 to "90s", 120 to "2m"),
                        row1Selected = tratakaOpenSec,
                        onRow1Select = { tratakaOpenSec = it },
                        row2Label = "Closed-eye rest",
                        row2Options = listOf(30 to "30s", 60 to "60s", 90 to "90s", 120 to "2m"),
                        row2Selected = tratakaClosedSec,
                        onRow2Select = { tratakaClosedSec = it },
                        stepper1Label = "Gaze Cycles",
                        stepper1Value = "$rounds",
                        onStepper1Minus = { if (rounds > 1) rounds-- },
                        onStepper1Plus = { if (rounds < 6) rounds++ },
                    )

                    "antar_mouna" -> AntarMounaConfigCard(
                        selectedStages = antarMounaStages,
                        onSelectStages = { antarMounaStages = it },
                    )

                    else -> Unit
                }
            }
        }
    }

    if (showInfoTip) {
        Dialog(onDismissRequest = { showInfoTip = false }) {
            Surface(
                color = AbhyasColors.SurfaceCard,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = initial.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AbhyasColors.InkPrimary,
                    )
                    Text(
                        text = initial.techniqueTip.ifBlank { initial.essence },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AbhyasColors.InkSecondary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { showInfoTip = false },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.action_close), color = AbhyasColors.InkPrimary)
                    }
                }
            }
        }
    }

    if (showAddMantraDialog) {
        var name by remember { mutableStateOf("") }
        var scriptText by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showAddMantraDialog = false }) {
            Surface(
                color = AbhyasColors.SurfaceCard,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Add Mantra", style = MaterialTheme.typography.headlineSmall, color = AbhyasColors.InkPrimary)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AbhyasColors.AccentSandalwood,
                            unfocusedBorderColor = AbhyasColors.HairlineStrong,
                            focusedTextColor = AbhyasColors.InkPrimary,
                            unfocusedTextColor = AbhyasColors.InkPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = scriptText,
                        onValueChange = { scriptText = it },
                        label = { Text("Mantra Text") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AbhyasColors.AccentSandalwood,
                            unfocusedBorderColor = AbhyasColors.HairlineStrong,
                            focusedTextColor = AbhyasColors.InkPrimary,
                            unfocusedTextColor = AbhyasColors.InkPrimary,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showAddMantraDialog = false },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_cancel), color = AbhyasColors.InkSecondary)
                        }
                        Button(
                            onClick = {
                                onAddCustomMantra(name, scriptText)
                                showAddMantraDialog = false
                            },
                            enabled = name.isNotBlank() && scriptText.isNotBlank(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AbhyasColors.CtaAlabaster,
                                contentColor = AbhyasColors.OnCtaAlabaster,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BreathRhythmCard(
    ratio: List<Int>,
    rounds: Int,
    onPresetSelected: (List<Int>) -> Unit,
    onChangePhase: (index: Int, delta: Int) -> Unit,
    onRoundsMinus: () -> Unit,
    onRoundsPlus: () -> Unit,
) {
    val currentPresetKey = if (ratio[1] == 0) "${ratio[0]}:${ratio[2]}" else "${ratio[0]}:${ratio[1]}:${ratio[2]}"
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_breath_rhythm),
                    style = MaterialTheme.typography.labelSmall,
                    color = AbhyasColors.InkSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "4:4" to listOf(4, 0, 4, 0),
                        "4:8" to listOf(4, 0, 8, 0),
                        "4:4:8" to listOf(4, 4, 8, 0),
                        "4:8:8" to listOf(4, 8, 8, 0),
                    ).forEach { (label, values) ->
                        val active = currentPresetKey == label && ratio[3] == 0
                        Surface(
                            color = if (active) AbhyasColors.AccentSandalwoodSoft else Color.Transparent,
                            shape = RoundedCornerShape(999.dp),
                            border = if (active) BorderStroke(1.dp, AbhyasColors.HairlineGold) else null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onPresetSelected(values) },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            // 4-column interactive phase steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val phases = listOf(
                    Triple(0, "Inhale", ratio[0]),
                    Triple(1, "Hold", ratio[1]),
                    Triple(2, "Exhale", ratio[2]),
                    Triple(3, "Pause", ratio[3]),
                )
                phases.forEach { (idx, label, secs) ->
                    val highlighted = idx == 2 // subtle exhale focus accent
                    Surface(
                        color = AbhyasColors.Canvas.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (highlighted) AbhyasColors.HairlineGold else AbhyasColors.Hairline,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (highlighted) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                            )
                            Text(
                                text = "${secs}s",
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (highlighted) AbhyasColors.AccentSandalwood else if (secs == 0) AbhyasColors.InkMuted else AbhyasColors.InkPrimary,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "−",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AbhyasColors.InkSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onChangePhase(idx, -1) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                                Text(
                                    text = "+",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AbhyasColors.InkSecondary,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onChangePhase(idx, 1) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

            MinimalStepperRow(
                label = "Full Rounds (L→R + R→L)",
                value = "$rounds",
                onMinus = onRoundsMinus,
                onPlus = onRoundsPlus,
            )
        }
    }
}

@Composable
private fun <T, U> ParameterChipCard(
    sectionLabel: String,
    row1Label: String,
    row1Options: List<Pair<T, String>>,
    row1Selected: T,
    onRow1Select: (T) -> Unit,
    row2Label: String? = null,
    row2Options: List<Pair<U, String>>? = null,
    row2Selected: U? = null,
    onRow2Select: ((U) -> Unit)? = null,
    stepper1Label: String,
    stepper1Value: String,
    onStepper1Minus: () -> Unit,
    onStepper1Plus: () -> Unit,
    stepper2Label: String? = null,
    stepper2Value: String = "",
    onStepper2Minus: (() -> Unit)? = null,
    onStepper2Plus: (() -> Unit)? = null,
    stepper3Label: String? = null,
    stepper3Value: String = "",
    onStepper3Minus: (() -> Unit)? = null,
    onStepper3Plus: (() -> Unit)? = null,
) {
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = sectionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = AbhyasColors.InkSecondary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row1Label, style = MaterialTheme.typography.bodySmall, color = AbhyasColors.InkSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row1Options.forEach { (value, label) ->
                        val active = value == row1Selected
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onRow1Select(value) },
                            color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }
            }

            if (row2Label != null && row2Options != null && onRow2Select != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row2Label, style = MaterialTheme.typography.bodySmall, color = AbhyasColors.InkSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row2Options.forEach { (value, label) ->
                            val active = value == row2Selected
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onRow2Select(value) },
                                color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

            MinimalStepperRow(stepper1Label, stepper1Value, onStepper1Minus, onStepper1Plus)
            if (stepper2Label != null && onStepper2Minus != null && onStepper2Plus != null) {
                MinimalStepperRow(stepper2Label, stepper2Value, onStepper2Minus, onStepper2Plus)
            }
            if (stepper3Label != null && onStepper3Minus != null && onStepper3Plus != null) {
                MinimalStepperRow(stepper3Label, stepper3Value, onStepper3Minus, onStepper3Plus)
            }
        }
    }
}

@Composable
private fun <T> ParameterChipCard(
    sectionLabel: String,
    row1Label: String,
    row1Options: List<Pair<T, String>>,
    row1Selected: T,
    onRow1Select: (T) -> Unit,
    stepper1Label: String,
    stepper1Value: String,
    onStepper1Minus: () -> Unit,
    onStepper1Plus: () -> Unit,
    stepper2Label: String,
    stepper2Value: String,
    onStepper2Minus: () -> Unit,
    onStepper2Plus: () -> Unit,
    stepper3Label: String? = null,
    stepper3Value: String = "",
    onStepper3Minus: (() -> Unit)? = null,
    onStepper3Plus: (() -> Unit)? = null,
) = ParameterChipCard<T, Unit>(
    sectionLabel = sectionLabel,
    row1Label = row1Label,
    row1Options = row1Options,
    row1Selected = row1Selected,
    onRow1Select = onRow1Select,
    stepper1Label = stepper1Label,
    stepper1Value = stepper1Value,
    onStepper1Minus = onStepper1Minus,
    onStepper1Plus = onStepper1Plus,
    stepper2Label = stepper2Label,
    stepper2Value = stepper2Value,
    onStepper2Minus = onStepper2Minus,
    onStepper2Plus = onStepper2Plus,
    stepper3Label = stepper3Label,
    stepper3Value = stepper3Value,
    onStepper3Minus = onStepper3Minus,
    onStepper3Plus = onStepper3Plus,
)

@Composable
private fun MinimalStepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AbhyasColors.InkPrimary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = AbhyasColors.SurfaceElevated,
                shape = CircleShape,
                border = BorderStroke(1.dp, AbhyasColors.Hairline),
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMinus),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("−", color = AbhyasColors.InkPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = AbhyasColors.AccentSandalwood,
                modifier = Modifier.width(42.dp),
                textAlign = TextAlign.Center,
            )
            Surface(
                color = AbhyasColors.SurfaceElevated,
                shape = CircleShape,
                border = BorderStroke(1.dp, AbhyasColors.Hairline),
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onPlus),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("+", color = AbhyasColors.InkPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun NaamJapaConfigCard(
    mantras: List<CustomMantra>,
    selectedMantraId: String,
    selectedBeads: Int,
    selectedChantMode: String,
    onSelectMantra: (String) -> Unit,
    onSelectBeads: (Int) -> Unit,
    onSelectChantMode: (String) -> Unit,
    onOpenAddMantra: () -> Unit,
) {
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("MANTRA & MALA", style = MaterialTheme.typography.labelSmall, color = AbhyasColors.InkSecondary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenAddMantra)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = AbhyasColors.AccentSandalwood, modifier = Modifier.size(14.dp))
                    Text("Custom", style = MaterialTheme.typography.labelMedium, color = AbhyasColors.AccentSandalwood)
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mantras.forEach { m ->
                    val active = m.id == selectedMantraId
                    Surface(
                        color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectMantra(m.id) },
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = m.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkPrimary,
                            )
                            Text(
                                text = m.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = AbhyasColors.InkSecondary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(27 to "27", 54 to "54", 108 to "108", -1 to "Free").forEach { (count, label) ->
                    val active = selectedBeads == count
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectBeads(count) },
                        color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 9.dp),
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chant mode", style = MaterialTheme.typography.bodySmall, color = AbhyasColors.InkSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "progressive" to "3-Stage",
                        "vaikhari" to "Aloud",
                        "upamshu" to "Whisper",
                        "manasika" to "Silent",
                    ).forEach { (modeKey, label) ->
                        val active = selectedChantMode.equals(modeKey, ignoreCase = true)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectChantMode(modeKey) },
                            color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AntarMounaConfigCard(
    selectedStages: Int,
    onSelectStages: (Int) -> Unit,
) {
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("WITNESS DEPTH", style = MaterialTheme.typography.labelSmall, color = AbhyasColors.InkSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    2 to "2 Stages",
                    3 to "3 Stages",
                    4 to "4 Stages",
                ).forEach { (count, label) ->
                    val active = selectedStages == count
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectStages(count) },
                        color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 9.dp),
                        )
                    }
                }
            }
            Text(
                text = when (selectedStages) {
                    2 -> "Outer sounds → Observing thoughts gently"
                    4 -> "Outer sounds → Thoughts → Release → Open inner stillness"
                    else -> "Outer sounds → Watching thoughts → Letting thoughts dissolve"
                },
                style = MaterialTheme.typography.bodySmall,
                color = AbhyasColors.InkSecondary,
            )
        }
    }
}

@Composable
private fun BreathAnchorConfigCard(
    selectedAnchor: BreathAnchor,
    onSelectAnchor: (BreathAnchor) -> Unit,
) {
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("FOCUS ANCHOR", style = MaterialTheme.typography.labelSmall, color = AbhyasColors.InkSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    BreathAnchor.NOSTRILS to "Nostril",
                    BreathAnchor.NAVEL to "Navel",
                    BreathAnchor.CHEST to "Heart",
                    BreathAnchor.SPONTANEOUS_PAUSE to "Pause",
                ).forEach { (anchor, label) ->
                    val active = anchor == selectedAnchor
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectAnchor(anchor) },
                        color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 9.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidanceAndSoundCard(
    guidanceMode: GuidanceMode,
    soundPalette: SoundPalette,
    hapticsEnabled: Boolean,
    onSelectGuidanceMode: (GuidanceMode) -> Unit,
    onSelectSoundPalette: (SoundPalette) -> Unit,
    onToggleHaptics: () -> Unit,
) {
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_guidance_sound),
                    style = MaterialTheme.typography.labelSmall,
                    color = AbhyasColors.InkSecondary,
                )
                Text(
                    text = if (guidanceMode == GuidanceMode.SILENT) "Silent" else soundPalette.fullLabel(),
                    style = MaterialTheme.typography.labelMedium,
                    color = AbhyasColors.AccentSandalwood,
                )
            }

            // 3-way segmented control: Voice + Sound | Sound Only | Silent
            PillSegmentedControl(
                options = listOf(
                    Triple(GuidanceMode.VOICE_AND_SOUND, stringResource(R.string.label_voice_and_sound), null),
                    Triple(GuidanceMode.SOUND_ONLY, stringResource(R.string.label_sound_only), null),
                    Triple(GuidanceMode.SILENT, stringResource(R.string.label_silent), null),
                ),
                selected = guidanceMode,
                onSelect = onSelectGuidanceMode,
            )

            // 4 evenly spaced unclipped sound chips: Bowl | Bell | Flute | Chime
            if (guidanceMode != GuidanceMode.SILENT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        SoundPalette.SINGING_BOWL,
                        SoundPalette.TEMPLE_BELL,
                        SoundPalette.FLUTE_HARMONIC,
                        SoundPalette.WOODBLOCK,
                    ).forEach { palette ->
                        val active = palette == soundPalette
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectSoundPalette(palette) },
                            color = if (active) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(
                                1.dp,
                                if (active) AbhyasColors.HairlineGold else AbhyasColors.Hairline,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (active) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(AbhyasColors.AccentSandalwood),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = palette.shortLabel(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleHaptics),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Vibration,
                        contentDescription = null,
                        tint = AbhyasColors.InkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.label_gentle_haptics),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AbhyasColors.InkPrimary,
                    )
                }
                Switch(
                    checked = hapticsEnabled,
                    onCheckedChange = { onToggleHaptics() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AbhyasColors.OnCtaAlabaster,
                        checkedTrackColor = AbhyasColors.AccentSandalwood,
                        uncheckedThumbColor = AbhyasColors.InkSecondary,
                        uncheckedTrackColor = AbhyasColors.SurfaceElevated,
                        uncheckedBorderColor = AbhyasColors.HairlineStrong,
                    ),
                )
            }
        }
    }
}

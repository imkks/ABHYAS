package com.pranaflow.abhyas.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.engine.meditation.JapaStage
import com.pranaflow.abhyas.engine.player.PracticePhase
import com.pranaflow.abhyas.ui.components.AlabasterPrimaryButton
import com.pranaflow.abhyas.ui.state.AbhyasUiState
import com.pranaflow.abhyas.ui.state.GuidanceMode
import com.pranaflow.abhyas.ui.state.PlayerMode
import com.pranaflow.abhyas.ui.theme.AbhyasColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PracticePlayerScreen(
    state: AbhyasUiState,
    onClose: () -> Unit,
    onTogglePause: () -> Unit,
    onSkipTransition: () -> Unit,
    onSkipStep: () -> Unit,
    onReturnToNaturalBreath: () -> Unit,
    onCycleGuidanceMode: () -> Unit,
    onTapMalaBead: () -> Unit,
    onSelectJapaStage: (JapaStage) -> Unit,
) {
    val player = state.player
    val isJapaActive = player.mode == PlayerMode.NAAM_JAPA ||
        (player.mode == PlayerMode.PRANAYAMA_OR_CYCLE &&
            (player.stepTitle.contains("japa", ignoreCase = true) || player.primaryPracticeId.contains("naam", ignoreCase = true)))
    val isDharanaActive = player.mode == PlayerMode.PRANA_DHARANA ||
        (player.mode == PlayerMode.PRANAYAMA_OR_CYCLE && player.primaryPracticeId == "breath_awareness")

    Surface(
        color = AbhyasColors.PlayerCanvas,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 1. Whisper-Quiet Top Bar + 2px Session Progress Hairline
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.CenterStart),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = AbhyasColors.InkSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = player.stepTitle.ifEmpty { player.sessionName },
                            style = MaterialTheme.typography.headlineSmall,
                            color = AbhyasColors.InkPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = player.circuitContextLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = AbhyasColors.InkSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { player.overallProgress },
                    color = AbhyasColors.AccentSandalwood,
                    trackColor = AbhyasColors.Hairline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )
            }

            // 2. Center Sanctuary Focus (Transition / Breathing Halo / 108-Bead Mala Ring)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val adaptiveHaloSize = minOf(272.dp, (maxHeight - 108.dp).coerceAtLeast(180.dp))
                val adaptiveMalaSize = minOf(268.dp, (maxHeight - 100.dp).coerceAtLeast(188.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        player.isTransitioning -> {
                            CalmTransitionView(
                                nextTitle = player.transitionNextTitle,
                                guidance = player.transitionMudraGuidance,
                                secondsLeft = player.transitionSecondsLeft,
                                onSkip = onSkipTransition,
                            )
                        }

                        isJapaActive -> {
                            DhyanMalaCenterpiece(
                                mantraText = player.selectedMantra?.text ?: "ॐ नमः शिवाय",
                                elapsedSeconds = player.elapsedStepSeconds,
                                currentBead = state.malaCurrentBead,
                                targetBeads = state.malaTargetBeads,
                                stage = player.japaStage,
                                ringSize = adaptiveMalaSize,
                                onTapBead = onTapMalaBead,
                                onSelectStage = onSelectJapaStage,
                            )
                        }

                        isDharanaActive -> {
                            LuminousBreathHalo(
                                bigText = formatMmSs(player.elapsedStepSeconds),
                                phaseLabel = "BREATH AWARENESS",
                                cueLine = player.dharanaPrompt.ifBlank { "Observe natural incoming & outgoing breath" },
                                roundLine = "Target ${((player.stepDurationSeconds + 30) / 60).coerceAtLeast(1)} min",
                                accentColor = AbhyasColors.BreathExhale,
                                targetScale = 1.02f,
                                orbitProgress = (player.elapsedStepSeconds % 12) / 12f,
                                haloSize = adaptiveHaloSize,
                            )
                        }

                        player.mode == PlayerMode.YOGA_NIDRA -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                LuminousBreathHalo(
                                    bigText = formatMmSs(player.elapsedStepSeconds),
                                    phaseLabel = "YOGA NIDRA",
                                    cueLine = player.yogaNidraStage.ifBlank { "Rest effortlessly in stillness" },
                                    roundLine = "Guided deep rest",
                                    accentColor = AbhyasColors.BreathHold,
                                    targetScale = 1.0f,
                                    orbitProgress = player.overallProgress,
                                    haloSize = adaptiveHaloSize,
                                )
                                YogaNidraAudioStatusBanner(
                                    isDownloading = player.isDownloadingAudio,
                                    progress = player.audioDownloadProgress,
                                    notice = player.audioDownloadNotice,
                                )
                            }
                        }

                        else -> {
                            val frame = player.phaseFrame
                            if (frame != null) {
                                val (accent, scale) = when (frame.phase) {
                                    PracticePhase.PURAKA -> AbhyasColors.BreathInhale to 1.10f
                                    PracticePhase.ANTAR_KUMBHAKA -> AbhyasColors.BreathHold to 1.10f
                                    PracticePhase.RECHAKA -> AbhyasColors.BreathExhale to 0.90f
                                    PracticePhase.BAHYA_KUMBHAKA -> AbhyasColors.BreathBahya to 0.88f
                                    PracticePhase.NATURAL_BREATH -> AbhyasColors.BreathNatural to 1.0f
                                }
                                val phaseSubtitle = resolvePhaseSubtitle(frame.phase, frame.phaseTitle)
                                val phaseProgress = if (frame.phaseTargetSeconds > 0) {
                                    ((frame.secondsInPhase - 1).toFloat() / frame.phaseTargetSeconds.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                val bigReadout = if (frame.phaseTargetSeconds > 0) {
                                    val remaining = (frame.phaseTargetSeconds - frame.secondsInPhase + 1)
                                        .coerceIn(1, frame.phaseTargetSeconds)
                                    "%02d".format(remaining)
                                } else {
                                    formatMmSs(player.elapsedStepSeconds)
                                }
                                LuminousBreathHalo(
                                    bigText = bigReadout,
                                    phaseLabel = phaseSubtitle,
                                    cueLine = frame.cueText,
                                    roundLine = "Round ${frame.currentRound} of ${frame.totalRounds}",
                                    accentColor = accent,
                                    targetScale = scale,
                                    orbitProgress = phaseProgress,
                                    haloSize = adaptiveHaloSize,
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    LuminousBreathHalo(
                                        bigText = formatMmSs(player.elapsedStepSeconds),
                                        phaseLabel = player.stepTitle.uppercase(),
                                        cueLine = player.yogaNidraStage.ifBlank { "Sit comfortably · breathe smoothly & effortlessly" },
                                        roundLine = player.circuitContextLabel,
                                        accentColor = AbhyasColors.AccentSandalwood,
                                        targetScale = 1.0f,
                                        orbitProgress = player.overallProgress,
                                        haloSize = adaptiveHaloSize,
                                    )
                                    YogaNidraAudioStatusBanner(
                                        isDownloading = player.isDownloadingAudio,
                                        progress = player.audioDownloadProgress,
                                        notice = player.audioDownloadNotice,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Grounded Minimal Bottom Controls (Symmetrically centered along the halo axis)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val showSkipStep = player.totalSteps > 1 && player.mode == PlayerMode.PRANAYAMA_OR_CYCLE

                // Primary Transport Row: Dead-center 68dp Play/Pause button with symmetric side spacing
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSkipStep) {
                        // Symmetric left spacer matching the right Skip button so Play/Pause stays dead-center
                        Spacer(modifier = Modifier.size(46.dp))
                        Spacer(modifier = Modifier.width(24.dp))
                    }

                    Surface(
                        color = AbhyasColors.SurfaceElevated,
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (player.isPaused) AbhyasColors.HairlineGold else AbhyasColors.HairlineStrong,
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onTogglePause),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (player.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (player.isPaused) "Resume" else "Pause",
                                tint = AbhyasColors.InkPrimary,
                                modifier = Modifier
                                    .size(28.dp)
                                    .offset(x = if (player.isPaused) 1.5.dp else 0.dp),
                            )
                        }
                    }

                    if (showSkipStep) {
                        Spacer(modifier = Modifier.width(24.dp))
                        Surface(
                            color = AbhyasColors.SurfaceCard,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AbhyasColors.Hairline),
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onSkipStep),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = "Next step",
                                    tint = AbhyasColors.InkSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Centered Single Audio Guidance Mode Pill (Voice & Bells -> Bells Only -> Silent)
                val audioPillText = when (player.guidanceMode) {
                    GuidanceMode.VOICE_AND_SOUND -> stringResource(R.string.player_mode_voice_bells)
                    GuidanceMode.SOUND_ONLY -> stringResource(R.string.player_mode_bells_only)
                    GuidanceMode.SILENT -> stringResource(R.string.player_mode_silent)
                }
                val audioPillIcon = when (player.guidanceMode) {
                    GuidanceMode.VOICE_AND_SOUND -> Icons.AutoMirrored.Outlined.VolumeUp
                    GuidanceMode.SOUND_ONLY -> Icons.Outlined.NotificationsNone
                    GuidanceMode.SILENT -> Icons.AutoMirrored.Outlined.VolumeOff
                }
                Surface(
                    color = AbhyasColors.SurfaceCard,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (player.guidanceMode == GuidanceMode.SILENT) AbhyasColors.Hairline else AbhyasColors.HairlineGold,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCycleGuidanceMode),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = audioPillIcon,
                            contentDescription = audioPillText,
                            tint = if (player.guidanceMode == GuidanceMode.SILENT) {
                                AbhyasColors.InkMuted
                            } else {
                                AbhyasColors.AccentSandalwood
                            },
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = audioPillText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (player.guidanceMode == GuidanceMode.SILENT) {
                                AbhyasColors.InkMuted
                            } else {
                                AbhyasColors.InkSecondary
                            },
                            maxLines = 1,
                        )
                    }
                }

                // Understated safe release pill (always calm, never alarm red)
                if (player.isPranayamaStep) {
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onReturnToNaturalBreath),
                    ) {
                        Text(
                            text = stringResource(R.string.action_return_natural_breath),
                            style = MaterialTheme.typography.labelMedium,
                            color = AbhyasColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YogaNidraAudioStatusBanner(
    isDownloading: Boolean,
    progress: Float?,
    notice: String?,
) {
    if (!isDownloading && notice.isNullOrBlank()) return
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
    ) {
        Column(
            modifier = Modifier
                .width(240.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isDownloading) {
                val pctText = progress?.let { " ${(it * 100).toInt()}%" } ?: "…"
                Text(
                    text = "Downloading guided audio$pctText",
                    style = MaterialTheme.typography.labelMedium,
                    color = AbhyasColors.InkPrimary,
                )
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        color = AbhyasColors.AccentSandalwood,
                        trackColor = AbhyasColors.SurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                } else {
                    LinearProgressIndicator(
                        color = AbhyasColors.AccentSandalwood,
                        trackColor = AbhyasColors.SurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                }
            } else if (!notice.isNullOrBlank()) {
                Text(
                    text = notice,
                    style = MaterialTheme.typography.labelMedium,
                    color = AbhyasColors.InkSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun LuminousBreathHalo(
    bigText: String,
    phaseLabel: String,
    cueLine: String,
    roundLine: String,
    accentColor: Color,
    targetScale: Float,
    orbitProgress: Float,
    haloSize: Dp = 286.dp,
) {
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 850),
        label = "quietBreathHalo",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            modifier = Modifier
                .size(haloSize)
                .scale(animatedScale),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f

                // Soft luminous radial aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.22f),
                            accentColor.copy(alpha = 0.06f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = maxR,
                    ),
                    radius = maxR,
                    center = center,
                )

                // Three concentric hairline rings
                drawCircle(
                    color = accentColor.copy(alpha = 0.14f),
                    radius = maxR * 0.90f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.24f),
                    radius = maxR * 0.80f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                val mainR = maxR * 0.70f
                drawCircle(
                    color = accentColor.copy(alpha = 0.65f),
                    radius = mainR,
                    center = center,
                    style = Stroke(width = 1.3.dp.toPx()),
                )

                // Orbital luminous dot along the main ring
                val angleRad = (-90.0 + orbitProgress * 360.0) * PI / 180.0
                val dotPos = Offset(
                    x = center.x + (mainR * cos(angleRad)).toFloat(),
                    y = center.y + (mainR * sin(angleRad)).toFloat(),
                )
                drawCircle(color = accentColor.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = dotPos)
                drawCircle(color = AbhyasColors.InkPrimary, radius = 3.2.dp.toPx(), center = dotPos)
            }

            Column(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = bigText,
                    style = MaterialTheme.typography.displayLarge,
                    color = AbhyasColors.InkPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = phaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = cueLine,
                style = MaterialTheme.typography.bodyMedium,
                color = AbhyasColors.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = roundLine,
                style = MaterialTheme.typography.bodySmall,
                color = AbhyasColors.InkSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DhyanMalaCenterpiece(
    mantraText: String,
    elapsedSeconds: Int,
    currentBead: Int,
    targetBeads: Int,
    stage: JapaStage,
    ringSize: Dp = 278.dp,
    onTapBead: () -> Unit,
    onSelectStage: (JapaStage) -> Unit,
) {
    val totalDots = if (targetBeads > 0) targetBeads.coerceAtMost(108) else 108
    val filledDots = if (targetBeads > 0) {
        ((currentBead.toFloat() / targetBeads.toFloat()) * totalDots).toInt().coerceIn(0, totalDots)
    } else {
        currentBead % totalDots
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // 108-bead circular dotted ring with perfectly centered content (tap anywhere to count)
        Box(
            modifier = Modifier
                .size(ringSize)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTapBead,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension * 0.44f

                // Soft central sandalwood bloom
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AbhyasColors.AccentSandalwood.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = size.minDimension * 0.48f,
                    ),
                    radius = size.minDimension * 0.48f,
                    center = center,
                )

                // Draw beads around the circle starting at 12 o'clock (Meru)
                for (i in 0 until totalDots) {
                    val angle = (-90.0 + (i.toDouble() / totalDots.toDouble()) * 360.0) * PI / 180.0
                    val pos = Offset(
                        x = center.x + (radius * cos(angle)).toFloat(),
                        y = center.y + (radius * sin(angle)).toFloat(),
                    )
                    val isMeru = i == 0
                    val isActive = i == filledDots && filledDots > 0
                    val isFilled = i < filledDots

                    when {
                        isMeru -> {
                            drawCircle(AbhyasColors.AccentSandalwood.copy(alpha = 0.3f), radius = 7.dp.toPx(), center = pos)
                            drawCircle(AbhyasColors.InkPrimary, radius = 3.dp.toPx(), center = pos)
                        }
                        isActive -> {
                            drawCircle(AbhyasColors.AccentSandalwood.copy(alpha = 0.35f), radius = 7.dp.toPx(), center = pos)
                            drawCircle(AbhyasColors.AccentSandalwood, radius = 3.dp.toPx(), center = pos)
                        }
                        isFilled -> {
                            drawCircle(AbhyasColors.AccentSandalwood.copy(alpha = 0.85f), radius = 1.6.dp.toPx(), center = pos)
                        }
                        else -> {
                            drawCircle(Color.White.copy(alpha = 0.14f), radius = 1.2.dp.toPx(), center = pos)
                        }
                    }
                }
            }

            // Dead-center mantra, timer & tap cue with generous inner margin
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 36.dp),
            ) {
                Text(
                    text = mantraText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = AbhyasColors.AccentSandalwood,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
                Text(
                    text = formatMmSs(elapsedSeconds),
                    style = MaterialTheme.typography.displayMedium,
                    color = AbhyasColors.InkPrimary,
                    textAlign = TextAlign.Center,
                )
                val beadCounter = if (targetBeads > 0) "$currentBead / $targetBeads" else "$currentBead"
                Text(
                    text = beadCounter,
                    style = MaterialTheme.typography.labelMedium,
                    color = AbhyasColors.AccentSandalwood,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "TAP TO COUNT",
                    style = MaterialTheme.typography.labelSmall,
                    color = AbhyasColors.InkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Clean Aloud · Whisper · Silent stage pill
        Surface(
            color = AbhyasColors.SurfaceCard,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, AbhyasColors.Hairline),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val stages = listOf(
                    JapaStage.VAIKHARI to "Aloud",
                    JapaStage.UPAMSHU to "Whisper",
                    JapaStage.MANASIKA to "Silent",
                )
                stages.forEachIndexed { idx, (s, label) ->
                    val active = stage == s || (stage == JapaStage.LAYA && s == JapaStage.MANASIKA)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectStage(s) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(AbhyasColors.AccentSandalwood),
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) AbhyasColors.InkPrimary else AbhyasColors.InkMuted,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                    if (idx < stages.lastIndex) {
                        Text("·", color = AbhyasColors.InkMuted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalmTransitionView(
    nextTitle: String,
    guidance: String,
    secondsLeft: Int,
    onSkip: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "NEXT EXERCISE",
            style = MaterialTheme.typography.labelSmall,
            color = AbhyasColors.AccentSandalwood,
        )
        Text(
            text = nextTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = AbhyasColors.InkPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "%02ds".format(secondsLeft),
            style = MaterialTheme.typography.displayMedium,
            color = AbhyasColors.AccentSandalwood,
        )
        Text(
            text = guidance,
            style = MaterialTheme.typography.bodyMedium,
            color = AbhyasColors.InkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        AlabasterPrimaryButton(
            text = stringResource(R.string.action_skip_transition),
            onClick = onSkip,
            modifier = Modifier.width(200.dp),
        )
    }
}

private fun resolvePhaseSubtitle(phase: PracticePhase, phaseTitle: String): String {
    val upper = phaseTitle.uppercase()
    return when {
        upper.contains("EXHALATIONS") -> "ACTIVE EXHALES"
        upper.contains("BELLOWS") -> "ACTIVE BELLOWS"
        upper.contains("HUMMING") -> "HUM · BHRAMARI"
        upper.contains("PREPARE NEXT") -> "NEXT ROUND"
        upper.contains("NATURAL REST") -> "NATURAL REST"
        upper.contains("COMPLETE") || upper.contains("STILLNESS") -> "COMPLETE"
        else -> when (phase) {
            PracticePhase.PURAKA -> "INHALE · PURAKA"
            PracticePhase.ANTAR_KUMBHAKA -> "HOLD · KUMBHAKA"
            PracticePhase.RECHAKA -> "EXHALE · RECHAKA"
            PracticePhase.BAHYA_KUMBHAKA -> "PAUSE · BAHYA"
            PracticePhase.NATURAL_BREATH -> "NATURAL BREATH"
        }
    }
}

private fun formatMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

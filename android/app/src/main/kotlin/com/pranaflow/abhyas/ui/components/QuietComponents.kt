package com.pranaflow.abhyas.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.data.models.AudioPreferences
import com.pranaflow.abhyas.data.models.ReminderSettings
import com.pranaflow.abhyas.engine.player.SoundPalette
import com.pranaflow.abhyas.ui.state.GuidanceMode
import com.pranaflow.abhyas.ui.theme.AbhyasColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class AbhyasTab(val route: String) {
    TODAY("today"),
    EXPLORE("explore"),
    PROGRESS("progress"),
}

@Composable
fun ActiveSessionMiniBar(
    title: String,
    elapsedSeconds: Int,
    isPaused: Boolean,
    onReturnToPlayer: () -> Unit,
    onTogglePause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safe = elapsedSeconds.coerceAtLeast(0)
    val timer = "%02d:%02d".format(safe / 60, safe % 60)
    val statusText = if (isPaused) {
        stringResource(R.string.player_mini_paused)
    } else {
        "$timer · ${stringResource(R.string.player_mini_active)}"
    }

    Surface(
        color = AbhyasColors.SurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, AbhyasColors.HairlineGold),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onReturnToPlayer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isPaused) AbhyasColors.InkMuted else AbhyasColors.AccentSandalwood),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title.ifBlank { stringResource(R.string.app_name) },
                    style = MaterialTheme.typography.titleSmall,
                    color = AbhyasColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = AbhyasColors.AccentSandalwood,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onTogglePause) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (isPaused) "Resume" else "Pause",
                    tint = AbhyasColors.InkPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = AbhyasColors.InkSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
fun QuietBottomBar(
    currentTab: AbhyasTab,
    onTabSelected: (AbhyasTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AbhyasColors.Canvas),
    ) {
        HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val items = listOf(
                Triple(AbhyasTab.TODAY, stringResource(R.string.nav_today), Icons.Outlined.WbTwilight),
                Triple(AbhyasTab.EXPLORE, stringResource(R.string.nav_explore), Icons.Outlined.Explore),
                Triple(AbhyasTab.PROGRESS, stringResource(R.string.nav_progress), Icons.Outlined.BarChart),
            )
            items.forEach { (tab, label, icon) ->
                val selected = tab == currentTab
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onTabSelected(tab) },
                        )
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) AbhyasColors.InkPrimary else AbhyasColors.InkMuted,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) AbhyasColors.InkPrimary else AbhyasColors.InkSecondary,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (selected) AbhyasColors.AccentSandalwood else Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
fun <T> PillSegmentedControl(
    options: List<Triple<T, String, ImageVector?>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (value, label, icon) ->
                val isSelected = value == selected
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelect(value) },
                    color = if (isSelected) AbhyasColors.SurfacePillActive else Color.Transparent,
                    shape = RoundedCornerShape(999.dp),
                    border = if (isSelected) BorderStroke(1.dp, AbhyasColors.HairlineStrong) else null,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) AbhyasColors.InkPrimary else AbhyasColors.InkSecondary,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AlabasterPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showPlayIcon: Boolean = false,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AbhyasColors.CtaAlabaster,
            contentColor = AbhyasColors.OnCtaAlabaster,
            disabledContainerColor = AbhyasColors.SurfaceElevated,
            disabledContentColor = AbhyasColors.InkMuted,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
    ) {
        if (showPlayIcon) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * Custom thin-stroke geometric exercise symbols matching the Stitch Explore screens.
 */
@Composable
fun ExerciseGlyphIcon(
    exerciseId: String,
    modifier: Modifier = Modifier,
    tint: Color = AbhyasColors.AccentSandalwood,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(AbhyasColors.SurfaceDarkCircle),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            when (exerciseId.lowercase()) {
                "nadi_shodhana" -> {
                    // Mirrored breathing arcs (alternate nostrils)
                    val leftArc = Path().apply {
                        moveTo(cx * 0.45f, h * 0.16f)
                        quadraticTo(cx * 0.92f, cy, cx * 0.45f, h * 0.84f)
                    }
                    val rightArc = Path().apply {
                        moveTo(w - cx * 0.45f, h * 0.16f)
                        quadraticTo(w - cx * 0.92f, cy, w - cx * 0.45f, h * 0.84f)
                    }
                    drawPath(leftArc, tint, style = stroke)
                    drawPath(rightArc, tint, style = stroke)
                    drawCircle(tint, radius = 1.6.dp.toPx(), center = Offset(cx, cy))
                }
                "kapalbhati" -> {
                    // Cleansing solar pulse
                    drawCircle(tint, radius = w * 0.2f, center = Offset(cx, cy * 1.15f), style = stroke)
                    drawLine(tint, Offset(cx, h * 0.12f), Offset(cx, h * 0.34f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.24f, h * 0.26f), Offset(w * 0.38f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.76f, h * 0.26f), Offset(w * 0.62f, h * 0.42f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                }
                "ujjayi" -> {
                    // Calm ocean wave lines
                    for (offsetY in listOf(h * 0.36f, h * 0.64f)) {
                        val wave = Path().apply {
                            moveTo(w * 0.12f, offsetY)
                            quadraticTo(w * 0.32f, offsetY - h * 0.16f, cx, offsetY)
                            quadraticTo(w * 0.68f, offsetY + h * 0.16f, w * 0.88f, offsetY)
                        }
                        drawPath(wave, tint, style = stroke)
                    }
                }
                "bhramari" -> {
                    // Resonant hum bowl / acoustic arc
                    drawArc(
                        color = tint,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(w * 0.16f, h * 0.24f),
                        size = Size(w * 0.68f, h * 0.52f),
                        style = stroke,
                    )
                    drawArc(
                        color = tint,
                        startAngle = 210f,
                        sweepAngle = 120f,
                        useCenter = false,
                        topLeft = Offset(w * 0.26f, h * 0.20f),
                        size = Size(w * 0.48f, h * 0.36f),
                        style = stroke,
                    )
                    drawCircle(tint, radius = 1.7.dp.toPx(), center = Offset(cx, cy * 1.05f))
                }
                "sheetali" -> {
                    // Cooling water droplet
                    val dropColor = AbhyasColors.BreathExhale
                    val drop = Path().apply {
                        moveTo(cx, h * 0.14f)
                        quadraticTo(w * 0.84f, h * 0.56f, cx, h * 0.86f)
                        quadraticTo(w * 0.16f, h * 0.56f, cx, h * 0.14f)
                        close()
                    }
                    drawPath(drop, dropColor, style = stroke)
                    drawCircle(dropColor, radius = 1.4.dp.toPx(), center = Offset(cx, h * 0.60f))
                }
                "bhastrika" -> {
                    // Vertical bellows vitality arrow
                    drawLine(tint, Offset(cx, h * 0.18f), Offset(cx, h * 0.82f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    val topTip = Path().apply {
                        moveTo(w * 0.30f, h * 0.34f)
                        lineTo(cx, h * 0.16f)
                        lineTo(w * 0.70f, h * 0.34f)
                    }
                    val botTip = Path().apply {
                        moveTo(w * 0.30f, h * 0.66f)
                        lineTo(cx, h * 0.84f)
                        lineTo(w * 0.70f, h * 0.66f)
                    }
                    drawPath(topTip, tint, style = stroke)
                    drawPath(botTip, tint, style = stroke)
                }
                "naam_jaap", "om_chant" -> {
                    // Dotted 8-bead miniature mala ring
                    val r = w * 0.34f
                    for (i in 0 until 8) {
                        val angle = (i * 45.0) * PI / 180.0
                        val px = cx + (r * cos(angle)).toFloat()
                        val py = cy + (r * sin(angle)).toFloat()
                        drawCircle(tint, radius = if (i == 6) 2.1.dp.toPx() else 1.3.dp.toPx(), center = Offset(px, py))
                    }
                }
                "yoga_nidra", "savasana" -> {
                    // Tranquil crescent moon
                    val moon = Path().apply {
                        moveTo(w * 0.62f, h * 0.18f)
                        quadraticTo(w * 0.24f, h * 0.32f, w * 0.38f, h * 0.72f)
                        quadraticTo(w * 0.54f, h * 0.88f, w * 0.78f, h * 0.74f)
                        quadraticTo(w * 0.50f, h * 0.72f, w * 0.48f, h * 0.48f)
                        quadraticTo(w * 0.48f, h * 0.30f, w * 0.62f, h * 0.18f)
                    }
                    drawPath(moon, tint, style = stroke)
                }
                "trataka" -> {
                    // Quiet steady flame with inner bindu
                    val flame = Path().apply {
                        moveTo(cx, h * 0.14f)
                        quadraticTo(w * 0.78f, h * 0.52f, cx, h * 0.86f)
                        quadraticTo(w * 0.22f, h * 0.52f, cx, h * 0.14f)
                        close()
                    }
                    drawPath(flame, tint, style = stroke)
                    drawCircle(tint, radius = 1.6.dp.toPx(), center = Offset(cx, h * 0.60f))
                }
                "antar_mouna" -> {
                    // Quiet witness eye
                    val eye = Path().apply {
                        moveTo(w * 0.10f, cy)
                        quadraticTo(cx, h * 0.22f, w * 0.90f, cy)
                        quadraticTo(cx, h * 0.78f, w * 0.10f, cy)
                    }
                    drawPath(eye, tint, style = stroke)
                    drawCircle(tint, radius = 2.0.dp.toPx(), center = Offset(cx, cy))
                }
                else -> {
                    // Breath Awareness concentric stillness rings
                    drawCircle(tint, radius = w * 0.38f, center = Offset(cx, cy), style = stroke)
                    drawCircle(tint, radius = w * 0.18f, center = Offset(cx, cy), style = stroke)
                    drawCircle(tint, radius = 1.5.dp.toPx(), center = Offset(cx, cy))
                }
            }
        }
    }
}

fun SoundPalette.shortLabel(): String = when (this) {
    SoundPalette.SINGING_BOWL -> "Bowl"
    SoundPalette.TEMPLE_BELL -> "Bell"
    SoundPalette.FLUTE_HARMONIC -> "Flute"
    SoundPalette.WOODBLOCK -> "Chime"
}

fun SoundPalette.fullLabel(): String = when (this) {
    SoundPalette.SINGING_BOWL -> "Warm Singing Bowl"
    SoundPalette.TEMPLE_BELL -> "Temple Bell"
    SoundPalette.FLUTE_HARMONIC -> "Bamboo Flute"
    SoundPalette.WOODBLOCK -> "Soft Chime"
}

/**
 * Quiet 1-tap post-session completion overlay. Zero sliders, zero gamification.
 */
@Composable
fun MinimalCheckinDialog(
    practiceName: String,
    durationSeconds: Int,
    onSkip: () -> Unit,
    onSave: (feeling: String, note: String) -> Unit,
) {
    var selectedFeeling by remember { mutableStateOf("calm") }
    var note by remember { mutableStateOf("") }
    val mins = (durationSeconds / 60).coerceAtLeast(1)

    Dialog(onDismissRequest = onSkip) {
        Surface(
            color = AbhyasColors.SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.label_session_complete),
                        style = MaterialTheme.typography.headlineMedium,
                        color = AbhyasColors.InkPrimary,
                    )
                    Text(
                        text = "$practiceName · $mins min",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AbhyasColors.InkSecondary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.label_how_do_you_feel),
                        style = MaterialTheme.typography.labelMedium,
                        color = AbhyasColors.InkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "calm" to "Calm",
                            "still" to "Still",
                            "steady" to "Steady",
                            "restless" to "Restless",
                        ).forEach { (key, label) ->
                            val isSelected = selectedFeeling == key
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedFeeling = key },
                                color = if (isSelected) AbhyasColors.AccentSandalwoodSoft else AbhyasColors.SurfaceElevated,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) AbhyasColors.HairlineGold else AbhyasColors.Hairline,
                                ),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) AbhyasColors.AccentSandalwood else AbhyasColors.InkSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Optional reflection...", color = AbhyasColors.InkMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AbhyasColors.HairlineGold,
                        unfocusedBorderColor = AbhyasColors.HairlineStrong,
                        focusedTextColor = AbhyasColors.InkPrimary,
                        unfocusedTextColor = AbhyasColors.InkPrimary,
                        cursorColor = AbhyasColors.AccentSandalwood,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onSkip,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text(stringResource(R.string.action_skip), color = AbhyasColors.InkSecondary)
                    }
                    Button(
                        onClick = { onSave(selectedFeeling, note) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AbhyasColors.CtaAlabaster,
                            contentColor = AbhyasColors.OnCtaAlabaster,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text(stringResource(R.string.action_save), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/**
 * Quiet minimal preferences modal opened from the single gear icon on Progress.
 */
@Composable
fun MinimalPreferencesDialog(
    audioPreferences: AudioPreferences,
    reminderSettings: ReminderSettings,
    onToggleVoice: () -> Unit,
    onToggleBells: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleTanpura: () -> Unit,
    onUpdateReminders: (ReminderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = AbhyasColors.SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, AbhyasColors.HairlineStrong),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.label_preferences),
                        style = MaterialTheme.typography.headlineMedium,
                        color = AbhyasColors.InkPrimary,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = AbhyasColors.InkSecondary,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.label_guidance_sound),
                        style = MaterialTheme.typography.labelSmall,
                        color = AbhyasColors.InkSecondary,
                    )
                    MinimalToggleRow(
                        label = "Voice Cues",
                        checked = audioPreferences.voiceEnabled,
                        onToggle = onToggleVoice,
                    )
                    MinimalToggleRow(
                        label = "Timing Bells",
                        checked = audioPreferences.audioTonesEnabled,
                        onToggle = onToggleBells,
                    )
                    MinimalToggleRow(
                        label = "Ambient Tanpura",
                        checked = audioPreferences.tanpuraDroneEnabled,
                        onToggle = onToggleTanpura,
                    )
                    MinimalToggleRow(
                        label = stringResource(R.string.label_gentle_haptics),
                        checked = audioPreferences.hapticsEnabled,
                        onToggle = onToggleHaptics,
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = AbhyasColors.Hairline)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.label_reminders).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = AbhyasColors.InkSecondary,
                    )
                    MinimalToggleRow(
                        label = "Morning · %02d:%02d".format(reminderSettings.morningHour, reminderSettings.morningMinute),
                        checked = reminderSettings.morningEnabled,
                        onToggle = {
                            onUpdateReminders(reminderSettings.copy(morningEnabled = !reminderSettings.morningEnabled))
                        },
                    )
                    MinimalToggleRow(
                        label = "Night · %02d:%02d".format(reminderSettings.bedtimeHour, reminderSettings.bedtimeMinute),
                        checked = reminderSettings.bedtimeEnabled,
                        onToggle = {
                            onUpdateReminders(reminderSettings.copy(bedtimeEnabled = !reminderSettings.bedtimeEnabled))
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun MinimalToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = AbhyasColors.InkPrimary,
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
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

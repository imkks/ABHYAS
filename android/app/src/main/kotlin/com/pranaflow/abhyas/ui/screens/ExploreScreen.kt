package com.pranaflow.abhyas.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.ui.components.ExerciseGlyphIcon
import com.pranaflow.abhyas.ui.components.PillSegmentedControl
import com.pranaflow.abhyas.ui.state.AbhyasUiState
import com.pranaflow.abhyas.ui.state.ExerciseConfigModel
import com.pranaflow.abhyas.ui.state.ExploreCategory
import com.pranaflow.abhyas.ui.theme.AbhyasColors

@Composable
fun ExploreScreen(
    state: AbhyasUiState,
    onSelectCategory: (ExploreCategory) -> Unit,
    onOpenExercise: (String) -> Unit,
) {
    val visibleList = if (state.exploreCategory == ExploreCategory.PRANAYAMA) {
        state.pranayamaExercises
    } else {
        state.dhyanExercises
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AbhyasColors.Canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Editorial header (zero duplicate bar, zero avatar)
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.explore_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = AbhyasColors.InkPrimary,
                )
                Text(
                    text = stringResource(R.string.explore_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AbhyasColors.InkSecondary,
                )
            }
        }

        // Clean 2-tab pill switcher: Pranayama | Dhyan
        item {
            PillSegmentedControl(
                options = listOf(
                    Triple(ExploreCategory.PRANAYAMA, stringResource(R.string.label_pranayama), null),
                    Triple(ExploreCategory.DHYAN, stringResource(R.string.label_dhyan), null),
                ),
                selected = state.exploreCategory,
                onSelect = onSelectCategory,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        // Scannable individual exercise rows (zero paragraphs, zero badges, zero locks)
        items(visibleList, key = { it.id }) { exercise ->
            ExploreExerciseRow(
                exercise = exercise,
                onClick = { onOpenExercise(exercise.id) },
            )
        }
    }
}

@Composable
private fun ExploreExerciseRow(
    exercise: ExerciseConfigModel,
    onClick: () -> Unit,
) {
    Surface(
        color = AbhyasColors.SurfaceCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AbhyasColors.Hairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExerciseGlyphIcon(exerciseId = exercise.id)

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = exercise.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = AbhyasColors.InkPrimary,
                )
                Text(
                    text = exercise.essence,
                    style = MaterialTheme.typography.bodySmall,
                    color = AbhyasColors.InkSecondary,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = exercise.conciseConfigTag(),
                    style = MaterialTheme.typography.labelMedium,
                    color = AbhyasColors.InkSecondary,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = AbhyasColors.InkMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

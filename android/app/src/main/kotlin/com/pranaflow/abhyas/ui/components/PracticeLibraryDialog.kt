package com.pranaflow.abhyas.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.data.models.CustomMantra
import com.pranaflow.abhyas.data.repositories.ContentDocumentItem
import com.pranaflow.abhyas.data.repositories.LibraryGuideEntry
import com.pranaflow.abhyas.data.repositories.LibrarySection
import com.pranaflow.abhyas.ui.theme.SanctuaryColors

private enum class LibraryTab {
    PRANAYAMA,
    DHYAN,
    MUDRAS_BANDHAS,
    PREPARATION_MANTRAS,
    TEACHER_CONTENT,
}

@Composable
fun PracticeLibraryDialog(
    guideEntries: List<LibraryGuideEntry>,
    mantras: List<CustomMantra>,
    contentDocuments: List<ContentDocumentItem>,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableStateOf(LibraryTab.PRANAYAMA) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = SanctuaryColors.Surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, SanctuaryColors.OutlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 14.dp, vertical = 18.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 16.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            tint = SanctuaryColors.Primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.library_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = SanctuaryColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.library_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = SanctuaryColors.OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = SanctuaryColors.OnSurfaceVariant,
                        )
                    }
                }

                // Filter Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val tabs = listOf(
                        LibraryTab.PRANAYAMA to LibrarySection.PRANAYAMA.label,
                        LibraryTab.DHYAN to LibrarySection.DHYAN.label,
                        LibraryTab.MUDRAS_BANDHAS to LibrarySection.MUDRAS_BANDHAS.label,
                        LibraryTab.PREPARATION_MANTRAS to LibrarySection.PREPARATION_MANTRAS.label,
                        LibraryTab.TEACHER_CONTENT to "${stringResource(R.string.library_tab_manifest)} (${contentDocuments.size})",
                    )
                    tabs.forEach { (tab, label) ->
                        val selected = selectedTab == tab
                        Surface(
                            color = if (selected) SanctuaryColors.PrimaryContainer else SanctuaryColors.SurfaceContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.clickable { selectedTab = tab },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) SanctuaryColors.OnPrimaryContainer else SanctuaryColors.OnSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = SanctuaryColors.OutlineVariant.copy(alpha = 0.3f))

                // Content List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (selectedTab) {
                        LibraryTab.PRANAYAMA -> {
                            items(guideEntries.filter { it.section == LibrarySection.PRANAYAMA }, key = { it.id }) { entry ->
                                GuideEntryCard(entry)
                            }
                        }
                        LibraryTab.DHYAN -> {
                            items(guideEntries.filter { it.section == LibrarySection.DHYAN }, key = { it.id }) { entry ->
                                GuideEntryCard(entry)
                            }
                        }
                        LibraryTab.MUDRAS_BANDHAS -> {
                            items(guideEntries.filter { it.section == LibrarySection.MUDRAS_BANDHAS }, key = { it.id }) { entry ->
                                GuideEntryCard(entry)
                            }
                        }
                        LibraryTab.PREPARATION_MANTRAS -> {
                            items(guideEntries.filter { it.section == LibrarySection.PREPARATION_MANTRAS }, key = { it.id }) { entry ->
                                GuideEntryCard(entry)
                            }
                            if (mantras.isNotEmpty()) {
                                item(key = "mantras_header") {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Mantra Collection",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SanctuaryColors.Primary,
                                    )
                                }
                                items(mantras, key = { "mantra_${it.id}" }) { mantra ->
                                    MantraLibraryCard(mantra)
                                }
                            }
                        }
                        LibraryTab.TEACHER_CONTENT -> {
                            if (contentDocuments.isEmpty()) {
                                item(key = "manifest_empty") {
                                    Surface(
                                        color = SanctuaryColors.SurfaceContainer,
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.library_manifest_empty),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SanctuaryColors.OnSurfaceVariant,
                                            modifier = Modifier.padding(16.dp),
                                        )
                                    }
                                }
                            } else {
                                items(contentDocuments, key = { it.entry.id }) { doc ->
                                    ManifestDocumentCard(doc)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideEntryCard(entry: LibraryGuideEntry) {
    Surface(
        color = SanctuaryColors.SurfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SanctuaryColors.OutlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = SanctuaryColors.OnSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = SanctuaryColors.SurfaceHigh,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = entry.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = SanctuaryColors.Primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (entry.sanskrit.isNotBlank()) {
                Text(
                    text = entry.sanskrit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SanctuaryColors.Secondary,
                )
            }

            Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodySmall,
                color = SanctuaryColors.OnSurfaceVariant,
            )

            if (entry.detailText.isNotBlank()) {
                Surface(
                    color = SanctuaryColors.SurfaceLow,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = entry.detailLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = SanctuaryColors.Primary,
                        )
                        Text(
                            text = entry.detailText,
                            style = MaterialTheme.typography.bodySmall,
                            color = SanctuaryColors.OnSurface,
                        )
                    }
                }
            }

            entry.cautionNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = SanctuaryColors.Secondary,
                )
            }
        }
    }
}

@Composable
private fun MantraLibraryCard(mantra: CustomMantra) {
    Surface(
        color = SanctuaryColors.SurfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SanctuaryColors.OutlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = mantra.name,
                style = MaterialTheme.typography.titleSmall,
                color = SanctuaryColors.OnSurface,
            )
            Text(
                text = mantra.text,
                style = MaterialTheme.typography.bodyLarge,
                color = SanctuaryColors.Primary,
            )
            if (mantra.transliteration.isNotBlank()) {
                Text(
                    text = mantra.transliteration,
                    style = MaterialTheme.typography.labelMedium,
                    color = SanctuaryColors.Secondary,
                )
            }
            mantra.meaning?.takeIf { it.isNotBlank() }?.let { meaning ->
                Text(
                    text = meaning,
                    style = MaterialTheme.typography.bodySmall,
                    color = SanctuaryColors.OnSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ManifestDocumentCard(doc: ContentDocumentItem) {
    val approved = !doc.isPendingReview
    Surface(
        color = SanctuaryColors.SurfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SanctuaryColors.OutlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = SanctuaryColors.OnSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    color = if (approved) SanctuaryColors.PrimaryContainer.copy(alpha = 0.25f) else SanctuaryColors.SurfaceHigh,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (approved) Icons.Outlined.CheckCircle else Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = if (approved) SanctuaryColors.Primary else SanctuaryColors.OnSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (approved) {
                                doc.entry.reviewer?.let { "Approved · $it" }
                                    ?: stringResource(R.string.library_status_approved)
                            } else {
                                stringResource(R.string.library_status_pending)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (approved) SanctuaryColors.Primary else SanctuaryColors.OnSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = "${doc.entry.type.replace('_', ' ')} · ${doc.entry.language} · ${doc.entry.contentPath}",
                style = MaterialTheme.typography.labelSmall,
                color = SanctuaryColors.OnSurfaceVariant,
            )

            Surface(
                color = SanctuaryColors.SurfaceLow,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = doc.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (approved) SanctuaryColors.OnSurface else SanctuaryColors.OnSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                )
            }
        }
    }
}

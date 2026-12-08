package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.logic.DownloadRouter
import com.example.domain.logic.UrlExtractor
import com.example.domain.model.ExtractionErrorKind
import com.example.domain.model.FormatCategory
import com.example.domain.model.FormatOption
import com.example.domain.model.MediaInfoResult
import com.example.domain.model.PlaylistEntry
import com.example.ui.components.ExpressiveSegmentedControl
import com.example.ui.theme.StaggeredEntrance
import com.example.ui.theme.bounceClick
import com.example.ui.viewmodel.ExtractionUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatsBottomSheet(
    state: ExtractionUiState,
    connectionsCount: Int,
    telegramConfigured: Boolean,
    sendToTelegram: Boolean,
    reduceAnimations: Boolean,
    onToggleSendToTelegram: (Boolean) -> Unit,
    onSelectFormat: (MediaInfoResult, FormatOption) -> Unit,
    onOpenPlaylistEntry: (PlaylistEntry, MediaInfoResult) -> Unit,
    onDownloadAllEntries: (List<PlaylistEntry>, MediaInfoResult) -> Unit,
    onRetry: (String) -> Unit,
    onRetryWithCookies: (String) -> Unit,
    onOpenCookies: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (state is ExtractionUiState.Idle) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            when (state) {
                is ExtractionUiState.Loading -> {
                    LoadingSkeletonContent(url = state.url, onCancel = onDismiss)
                }

                is ExtractionUiState.Error -> {
                    ErrorContent(
                        error = state,
                        onRetry = { onRetry(state.url) },
                        onRetryWithCookies = { onRetryWithCookies(state.url) },
                        onOpenCookies = {
                            onDismiss()
                            onOpenCookies()
                        },
                        onClose = onDismiss,
                    )
                }

                is ExtractionUiState.Success -> {
                    val info = state.result

                    // Header card
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!info.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = info.thumbnailUrl,
                                contentDescription = info.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(22.dp)),
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(84.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when {
                                            info.isCollection -> Icons.Rounded.PlaylistPlay
                                            info.isDirectFile -> Icons.Outlined.InsertDriveFile
                                            else -> Icons.Rounded.Movie
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(34.dp),
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = info.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val dur = UrlExtractor.formatDuration(info.durationSec)
                            val metaLine = buildString {
                                append(info.uploader)
                                if (info.isCollection) {
                                    append(" • ${info.entries.size} videos")
                                } else if (dur.isNotEmpty()) {
                                    append(" • $dur")
                                }
                            }
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!info.cookieSiteUsed.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Outlined.Cookie,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Using your ${info.cookieSiteUsed} account",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Per-download Telegram toggle
                    if (telegramConfigured) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Send to Telegram after download",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Switch(
                                    checked = sendToTelegram,
                                    onCheckedChange = onToggleSendToTelegram,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    if (info.isCollection) {
                        CollectionEntriesPicker(
                            info = info,
                            reduceAnimations = reduceAnimations,
                            onOpenEntry = { entry -> onOpenPlaylistEntry(entry, info) },
                            onDownloadAll = { onDownloadAllEntries(info.entries, info) },
                        )
                    } else if (info.isDirectFile && info.formats.size == 1) {
                        val directFmt = info.formats.first()
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Direct file ready",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = info.directFileName ?: info.title,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(info.directMimeType ?: directFmt.ext.uppercase()) },
                                    )
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(UrlExtractor.formatBytes(info.directFileSize)) },
                                    )
                                    AssistChip(
                                        onClick = {},
                                        label = {
                                            Text(
                                                if (info.acceptsRanges) "$connectionsCount connections" else "Single stream",
                                            )
                                        },
                                    )
                                }
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSelectFormat(info, directFmt)
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("direct_download_button"),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Download immediately")
                                }
                            }
                        }
                    } else {
                        var selectedCategory by remember(info.url) {
                            val hasCombined = info.formats.any { it.category == FormatCategory.COMBINED }
                            val hasVideoOnly = info.formats.any { it.category == FormatCategory.VIDEO_ONLY }
                            mutableStateOf(
                                when {
                                    hasCombined -> FormatCategory.COMBINED
                                    hasVideoOnly -> FormatCategory.VIDEO_ONLY
                                    else -> FormatCategory.AUDIO_ONLY
                                },
                            )
                        }

                        // Quick picks
                        val bestVideo = remember(info) { DownloadRouter.pickBestVideo(info.formats) }
                        val bestAudio = remember(info) { DownloadRouter.pickBestAudio(info.formats, "m4a") }
                        val anyAudio = remember(info) { DownloadRouter.pickBestAudio(info.formats, null) }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (bestVideo != null) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSelectFormat(info, bestVideo)
                                    },
                                    label = { Text("Best video (${bestVideo.qualityBadge})") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.HighQuality, contentDescription = null, Modifier.size(16.dp))
                                    },
                                )
                            }
                            if (bestAudio != null) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSelectFormat(info, bestAudio)
                                    },
                                    label = { Text("Best audio (${bestAudio.ext.uppercase()})") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.AudioFile, contentDescription = null, Modifier.size(16.dp))
                                    },
                                )
                            } else if (anyAudio != null) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSelectFormat(info, anyAudio)
                                    },
                                    label = { Text("Audio (${anyAudio.ext.uppercase()})") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.AudioFile, contentDescription = null, Modifier.size(16.dp))
                                    },
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        val categories = remember(info.formats) {
                            listOf(
                                FormatCategory.COMBINED to "Video+Audio (${info.formats.count { it.category == FormatCategory.COMBINED }})",
                                FormatCategory.VIDEO_ONLY to "Video (${info.formats.count { it.category == FormatCategory.VIDEO_ONLY }})",
                                FormatCategory.AUDIO_ONLY to "Audio (${info.formats.count { it.category == FormatCategory.AUDIO_ONLY }})",
                            )
                        }

                        ExpressiveSegmentedControl(
                            options = categories,
                            selected = selectedCategory,
                            reduceAnimations = reduceAnimations,
                            onSelect = { selectedCategory = it },
                        )

                        Spacer(Modifier.height(10.dp))

                        val filtered = remember(info.formats, selectedCategory) {
                            info.formats.filter { it.category == selectedCategory }
                        }

                        if (filtered.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No streams in this category. Try Video+Audio or Audio.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(320.dp),
                            ) {
                                itemsIndexed(filtered, key = { idx, it -> "${it.formatId}_${idx}" }) { idx, format ->
                                    StaggeredEntrance(index = idx, reduceAnimations = reduceAnimations) {
                                        FormatRowCard(
                                            format = format,
                                            reduceAnimations = reduceAnimations,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onSelectFormat(info, format)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ExtractionUiState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun CollectionEntriesPicker(
    info: MediaInfoResult,
    reduceAnimations: Boolean,
    onOpenEntry: (PlaylistEntry) -> Unit,
    onDownloadAll: () -> Unit,
) {
    val hasDirectFormats = remember(info.entries) { info.entries.any { it.directFormats.isNotEmpty() } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Tap any video to inspect formats",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasDirectFormats) {
                FilledTonalButton(
                    onClick = onDownloadAll,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("playlist_queue_all_button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Queue top ${info.entries.take(10).size}")
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
        ) {
            itemsIndexed(info.entries, key = { idx, item -> "${item.id}_$idx" }) { idx, entry ->
                StaggeredEntrance(index = idx, reduceAnimations = reduceAnimations) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .bounceClick(reduceAnimations = reduceAnimations) {
                                onOpenEntry(entry)
                            }
                            .testTag("playlist_entry_${entry.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (!entry.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = entry.thumbnailUrl,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 52.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(width = 72.dp, height = 52.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = buildString {
                                    entry.uploader?.takeIf { it.isNotBlank() }?.let { append(it) }
                                    val dur = UrlExtractor.formatDuration(entry.durationSec)
                                    if (dur.isNotEmpty()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(dur)
                                    }
                                    if (entry.directFormats.isNotEmpty()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("${entry.directFormats.size} streams ready")
                                    }
                                }
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Open video formats",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatRowCard(
    format: FormatOption,
    reduceAnimations: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .bounceClick(reduceAnimations = reduceAnimations, hapticOnClick = false, onClick = onClick)
            .testTag("format_row_${format.formatId}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = format.qualityBadge,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = format.ext.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    if (format.pairedAudioUrl != null && !format.formatNote.contains("Auto Merge", ignoreCase = true)) {
                        Text(
                            text = "+ Auto Merge",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (format.formatNote.contains("Auto Merge", ignoreCase = true)) {
                        Text(
                            text = "Auto Merge",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (format.isHls) {
                        Text(
                            text = "HLS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }

                val codecDetails = buildString {
                    if (format.vcodec != "none") append(format.vcodec)
                    if (format.acodec != "none") {
                        if (isNotEmpty()) append(" • ")
                        append(format.acodec)
                    }
                    format.tbrKbps?.let {
                        if (isNotEmpty()) append(" • ")
                        append("${it.toInt()} kbps")
                    }
                }
                if (codecDetails.isNotBlank()) {
                    Text(
                        text = codecDetails,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                val sizeStr = format.effectiveSizeBytes?.let { bytes ->
                    (if (format.isEstimatedSize) "~" else "") + UrlExtractor.formatBytes(bytes)
                } ?: "Stream"
                Text(
                    text = sizeStr,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download ${format.qualityBadge}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LoadingSkeletonContent(
    url: String,
    onCancel: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "skeleton_alpha",
    )
    val stages = remember {
        listOf(
            "Connecting IPv4…",
            "Extracting direct streams…",
            "Preparing unified formats…",
        )
    }
    var stageIdx by remember(url) { mutableIntStateOf(0) }
    LaunchedEffect(url) {
        while (stageIdx < stages.lastIndex) {
            kotlinx.coroutines.delay(900)
            stageIdx++
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stages[stageIdx], style = MaterialTheme.typography.titleLarge)
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)),
                )
            }
        }

        repeat(4) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)),
            )
        }
    }
}

@Composable
private fun ErrorContent(
    error: ExtractionUiState.Error,
    onRetry: () -> Unit,
    onRetryWithCookies: () -> Unit,
    onOpenCookies: () -> Unit,
    onClose: () -> Unit,
) {
    var showRawError by remember(error) { mutableStateOf(false) }
    val isAuthError = error.errorKind == ExtractionErrorKind.AUTH_REQUIRED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isAuthError) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
            ) {
                Icon(
                    imageVector = if (isAuthError) Icons.Outlined.Cookie else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = if (isAuthError) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.padding(12.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isAuthError) "Private or age-restricted link" else "Could not fetch formats",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = error.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isAuthError) {
                        "This looks private or age-restricted. Sign in with cookies to access it?"
                    } else {
                        error.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(
                    onClick = { showRawError = !showRawError },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("toggle_raw_error_button"),
                ) {
                    Text(
                        text = if (showRawError) "Hide raw error" else "View raw error",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showRawError) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                AnimatedVisibility(visible = showRawError) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = error.rawError,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(1f),
            ) {
                Text("Close")
            }
            if (isAuthError) {
                Button(
                    onClick = onOpenCookies,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("error_sign_in_button"),
                ) {
                    Icon(Icons.Outlined.Cookie, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign In")
                }
            } else {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("error_retry_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry")
                }
            }
        }

        if (!isAuthError) {
            TextButton(
                onClick = onRetryWithCookies,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("error_try_cookies_anyway_button"),
            ) {
                Icon(Icons.Outlined.Cookie, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try with saved cookies anyway")
            }
        }
    }
}

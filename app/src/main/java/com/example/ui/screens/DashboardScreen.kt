package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DashboardStats
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.VideoRecord
import com.example.data.model.WatchHistoryEntry
import com.example.data.storage.StorageProvider
import com.example.ui.components.DeleteVideoConfirmDialog
import com.example.ui.components.EditVideoDialog
import com.example.ui.components.StatMetricCard
import com.example.ui.components.VPlayEmptyState
import com.example.ui.components.VPlayVideoCard
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.util.formatBytes
import com.example.ui.util.formatDuration
import com.example.ui.util.formatTimestampShort

@Composable
fun DashboardScreen(
    profile: UserProfile?,
    stats: DashboardStats,
    videosState: UiState<List<VideoRecord>>,
    historyState: UiState<List<WatchHistoryEntry>>,
    storageProvider: StorageProvider,
    onNavigateUpload: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateHistory: () -> Unit,
    onPlayVideo: (String) -> Unit,
    onEditVideo: (VideoRecord, String, String) -> Unit,
    onDeleteVideo: (VideoRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingVideo by remember { mutableStateOf<VideoRecord?>(null) }
    var deletingVideo by remember { mutableStateOf<VideoRecord?>(null) }

    val videos = (videosState as? UiState.Success)?.data ?: emptyList()
    val history = (historyState as? UiState.Success)?.data ?: emptyList()
    val historyByVideoId = remember(history) { history.associateBy { it.videoId } }
    val videoById = remember(videos) { videos.associateBy { it.id } }

    val continueWatching = remember(history, videoById) {
        history.filter { entry -> videoById.containsKey(entry.videoId) }.take(8)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Hero Studio Header Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xE60B0C10),
                                        Color(0xB30B0C10),
                                        Color(0x660B0C10)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val firstName = profile?.displayName?.trim()?.substringBefore(" ")
                            ?.takeIf { it.isNotBlank() } ?: "Creator"
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                        ) {
                            Text(
                                text = "VPLAY STUDIO VAULT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "Welcome back, $firstName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${stats.totalVideos} videos • ${formatBytes(stats.totalStorageBytes)} stored privately",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Button(
                            onClick = onNavigateUpload,
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dashboard_quick_upload")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Quick Upload Video", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // KPI Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatMetricCard(
                    icon = Icons.Rounded.VideoLibrary,
                    label = "Videos",
                    value = stats.totalVideos.toString(),
                    accentColor = ElectricViolet,
                    subtitle = if (stats.conversionReadyCount > 0) "${stats.conversionReadyCount} MKV ready" else null,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    icon = Icons.Rounded.FolderZip,
                    label = "Storage Used",
                    value = formatBytes(stats.totalStorageBytes),
                    accentColor = CyberCyan,
                    subtitle = "of ${formatBytes(stats.storageQuotaBytes)}",
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    icon = Icons.Rounded.CheckCircleOutline,
                    label = "Completed",
                    value = stats.completedCount.toString(),
                    accentColor = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Storage Quota Bar
        item {
            val quotaFraction = (stats.totalStorageBytes.toFloat() / stats.storageQuotaBytes.toFloat()).coerceIn(0f, 1f)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Vault Capacity",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(quotaFraction * 100).toInt()}% used",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { quotaFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
        }

        // Continue Watching Carousel
        if (continueWatching.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recently Watched",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(onClick = onNavigateHistory) {
                        Text("See all")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(continueWatching, key = { it.videoId }) { entry ->
                        val video = videoById[entry.videoId]
                        if (video != null) {
                            ContinueWatchingCard(
                                video = video,
                                entry = entry,
                                storageProvider = storageProvider,
                                onClick = { onPlayVideo(video.id) }
                            )
                        }
                    }
                }
            }
        }

        // Recently Uploaded Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recently Uploaded",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (videos.isNotEmpty()) {
                    TextButton(onClick = onNavigateLibrary) {
                        Text("Browse library")
                    }
                }
            }
        }

        when (videosState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = videosState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (videos.isEmpty()) {
                    item {
                        VPlayEmptyState(
                            title = "Your vault is ready",
                            subtitle = "Import MP4, MOV, WebM, or MKV videos from your device to build your private library.",
                            actionLabel = "Upload First Video",
                            onAction = onNavigateUpload
                        )
                    }
                } else {
                    items(videos.take(5), key = { it.id }) { video ->
                        VPlayVideoCard(
                            video = video,
                            thumbnailFile = storageProvider.resolveThumbnailFile(video.thumbnailKey),
                            history = historyByVideoId[video.id],
                            onPlay = { onPlayVideo(video.id) },
                            onEdit = { editingVideo = video },
                            onDelete = { deletingVideo = video }
                        )
                    }
                }
            }
        }
    }

    editingVideo?.let { target ->
        EditVideoDialog(
            video = target,
            onDismiss = { editingVideo = null },
            onSave = { title, desc ->
                onEditVideo(target, title, desc)
                editingVideo = null
            }
        )
    }

    deletingVideo?.let { target ->
        DeleteVideoConfirmDialog(
            videoTitle = target.title,
            onDismiss = { deletingVideo = null },
            onConfirm = {
                onDeleteVideo(target)
                deletingVideo = null
            }
        )
    }
}

@Composable
private fun ContinueWatchingCard(
    video: VideoRecord,
    entry: WatchHistoryEntry,
    storageProvider: StorageProvider,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(240.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            VideoThumbnailBox(
                thumbnailFile = storageProvider.resolveThumbnailFile(video.thumbnailKey),
                durationMs = video.durationMs,
                format = video.videoFormat,
                resolutionLabel = video.resolutionLabel,
                progressFraction = entry.progressFraction,
                completed = entry.completed,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (entry.completed) {
                            "Completed • ${formatTimestampShort(entry.lastWatchedAt)}"
                        } else {
                            "Resume ${formatDuration(entry.playbackPositionMs)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

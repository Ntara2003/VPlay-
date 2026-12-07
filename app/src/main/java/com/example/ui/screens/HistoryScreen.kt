package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.UiState
import com.example.data.model.VideoFormat
import com.example.data.model.VideoRecord
import com.example.data.model.WatchHistoryEntry
import com.example.data.storage.StorageProvider
import com.example.ui.components.VPlayEmptyState
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.util.formatDuration
import com.example.ui.util.formatTimestampShort

enum class HistoryFilter(val label: String) {
    ALL("All"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed")
}

@Composable
fun HistoryScreen(
    historyState: UiState<List<WatchHistoryEntry>>,
    videosState: UiState<List<VideoRecord>>,
    storageProvider: StorageProvider,
    onPlayVideo: (videoId: String, startFromBeginning: Boolean) -> Unit,
    onRemoveHistory: (videoId: String) -> Unit,
    onNavigateLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    val videos = (videosState as? UiState.Success)?.data ?: emptyList()
    val videoById = remember(videos) { videos.associateBy { it.id } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HistoryFilter.entries.forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (historyState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(historyState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val filtered = remember(historyState.data, filter, videoById) {
                    historyState.data
                        .filter { videoById.containsKey(it.videoId) }
                        .filter { entry ->
                            when (filter) {
                                HistoryFilter.ALL -> true
                                HistoryFilter.IN_PROGRESS -> !entry.completed
                                HistoryFilter.COMPLETED -> entry.completed
                            }
                        }
                }

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 24.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        VPlayEmptyState(
                            title = "No watch history yet",
                            subtitle = "Videos you play automatically track playback timestamps so you can pick up right where you left off.",
                            actionLabel = "Browse My Videos",
                            onAction = onNavigateLibrary
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { it.videoId }) { entry ->
                            val video = videoById[entry.videoId]
                            if (video != null) {
                                HistoryRowCard(
                                    video = video,
                                    entry = entry,
                                    storageProvider = storageProvider,
                                    onResume = { onPlayVideo(video.id, false) },
                                    onRestart = { onPlayVideo(video.id, true) },
                                    onRemove = { onRemoveHistory(video.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRowCard(
    video: VideoRecord,
    entry: WatchHistoryEntry,
    storageProvider: StorageProvider,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onResume),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VideoThumbnailBox(
                thumbnailFile = storageProvider.resolveThumbnailFile(video.thumbnailKey),
                durationMs = video.durationMs,
                format = video.videoFormat,
                resolutionLabel = video.resolutionLabel,
                progressFraction = entry.progressFraction,
                completed = entry.completed,
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(16f / 9f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (entry.completed) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Completed",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSuccess
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${formatDuration(entry.playbackPositionMs)} / ${formatDuration(entry.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "Watched ${formatTimestampShort(entry.lastWatchedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onResume,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("history_resume_${video.id}")
                    ) {
                        Text(if (entry.completed) "Watch again" else "Resume")
                    }
                    if (!entry.completed && entry.playbackPositionMs > 3000L) {
                        TextButton(
                            onClick = onRestart,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Start over")
                        }
                    }
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("history_remove_${video.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove from history",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

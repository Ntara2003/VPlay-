package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.UiState
import com.example.data.model.VideoFormat
import com.example.data.model.VideoRecord
import com.example.data.model.VideoSortOption
import com.example.data.model.WatchHistoryEntry
import com.example.data.storage.StorageProvider
import com.example.ui.components.DeleteVideoConfirmDialog
import com.example.ui.components.EditVideoDialog
import com.example.ui.components.VPlayEmptyState
import com.example.ui.components.VPlayVideoCard

@Composable
fun LibraryScreen(
    videosState: UiState<List<VideoRecord>>,
    historyState: UiState<List<WatchHistoryEntry>>,
    searchQuery: String,
    sortOption: VideoSortOption,
    formatFilter: VideoFormat?,
    isGridView: Boolean,
    storageProvider: StorageProvider,
    onSearchChange: (String) -> Unit,
    onSortChange: (VideoSortOption) -> Unit,
    onFormatFilterChange: (VideoFormat?) -> Unit,
    onToggleLayout: () -> Unit,
    onNavigateUpload: () -> Unit,
    onPlayVideo: (String) -> Unit,
    onEditVideo: (VideoRecord, String, String) -> Unit,
    onDeleteVideo: (VideoRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var editingVideo by remember { mutableStateOf<VideoRecord?>(null) }
    var deletingVideo by remember { mutableStateOf<VideoRecord?>(null) }

    val history = (historyState as? UiState.Success)?.data ?: emptyList()
    val historyByVideoId = remember(history) { history.associateBy { it.videoId } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateUpload,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("library_upload_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Upload video")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search title, notes, or format…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("library_search_input")
                )

                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.testTag("library_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort videos")
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        VideoSortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (option == sortOption) "✓ ${option.label}" else option.label
                                    )
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSortChange(option)
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleLayout,
                    modifier = Modifier.testTag("library_layout_toggle")
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val formats = listOf<VideoFormat?>(null, VideoFormat.MP4, VideoFormat.MOV, VideoFormat.WEBM, VideoFormat.MKV)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(formats) { fmt ->
                    FilterChip(
                        selected = formatFilter == fmt,
                        onClick = { onFormatFilterChange(fmt) },
                        label = { Text(fmt?.label ?: "All formats") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (videosState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(videosState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    val items = videosState.data
                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 24.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (searchQuery.isNotBlank() || formatFilter != null) {
                                VPlayEmptyState(
                                    title = "No matching videos",
                                    subtitle = "Try clearing your search filter or format selection.",
                                    actionLabel = "Reset Filters",
                                    onAction = {
                                        onSearchChange("")
                                        onFormatFilterChange(null)
                                    }
                                )
                            } else {
                                VPlayEmptyState(
                                    title = "Your library is empty",
                                    subtitle = "Import MP4, MOV, WebM, or MKV files to watch with VPlay's custom player.",
                                    actionLabel = "Upload Video",
                                    onAction = onNavigateUpload
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = if (isGridView) GridCells.Adaptive(minSize = 260.dp) else GridCells.Fixed(1),
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items, key = { it.id }) { video ->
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

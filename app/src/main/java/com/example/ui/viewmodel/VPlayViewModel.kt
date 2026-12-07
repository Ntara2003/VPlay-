package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DashboardStats
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.data.model.UserProfile
import com.example.data.model.VideoFormat
import com.example.data.model.VideoRecord
import com.example.data.model.VideoSortOption
import com.example.data.model.WatchHistoryEntry
import com.example.data.preferences.PreferencesRepository
import com.example.data.repository.VPlayRepository
import com.example.data.storage.ConversionHookInfo
import com.example.data.storage.SourceVideoInspection
import com.example.data.storage.StorageProvider
import com.example.ui.theme.ThemeMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UploadUiState {
    data object Idle : UploadUiState
    data class Inspecting(val uri: Uri) : UploadUiState
    data class Ready(val uri: Uri, val inspection: SourceVideoInspection) : UploadUiState
    data class Uploading(val progress: Float, val stage: String) : UploadUiState
    data class Error(val message: String) : UploadUiState
}

class VPlayViewModel(
    private val repository: VPlayRepository,
    val storageProvider: StorageProvider,
    private val preferencesRepository: PreferencesRepository,
    val currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    userPhotoUrl: String?
) : ViewModel() {

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(VideoSortOption.NEWEST)
    val sortOption: StateFlow<VideoSortOption> = _sortOption.asStateFlow()

    private val _formatFilter = MutableStateFlow<VideoFormat?>(null)
    val formatFilter: StateFlow<VideoFormat?> = _formatFilter.asStateFlow()

    private val _isGridView = MutableStateFlow(true)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _uploadState = MutableStateFlow<UploadUiState>(UploadUiState.Idle)
    val uploadState: StateFlow<UploadUiState> = _uploadState.asStateFlow()

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UserPreferences()
        )

    val profileState: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null
        )

    val videosState: StateFlow<UiState<List<VideoRecord>>> = repository.observeVideos(currentUserId)
        .map<List<VideoRecord>, UiState<List<VideoRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing videos", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load videos"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val historyState: StateFlow<UiState<List<WatchHistoryEntry>>> =
        repository.observeWatchHistory(currentUserId)
            .map<List<WatchHistoryEntry>, UiState<List<WatchHistoryEntry>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing watch history", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load watch history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val filteredVideosState: StateFlow<UiState<List<VideoRecord>>> = combine(
        videosState,
        _searchQuery,
        _sortOption,
        _formatFilter
    ) { state, query, sort, format ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val q = query.trim().lowercase()
                val filtered = state.data.filter { video ->
                    val matchesQuery = q.isEmpty() ||
                        video.title.lowercase().contains(q) ||
                        video.description.lowercase().contains(q) ||
                        video.format.lowercase().contains(q)
                    val matchesFormat = format == null || video.videoFormat == format
                    matchesQuery && matchesFormat
                }
                val sorted = when (sort) {
                    VideoSortOption.NEWEST -> filtered.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    VideoSortOption.OLDEST -> filtered.sortedBy { it.createdAt ?: Timestamp(0, 0) }
                    VideoSortOption.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
                    VideoSortOption.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
                    VideoSortOption.SIZE_DESC -> filtered.sortedByDescending { it.fileSizeBytes }
                    VideoSortOption.DURATION_DESC -> filtered.sortedByDescending { it.durationMs }
                }
                UiState.Success(sorted)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
    )

    val dashboardStats: StateFlow<DashboardStats> = combine(videosState, historyState) { vids, hist ->
        val videoList = (vids as? UiState.Success)?.data ?: emptyList()
        val historyList = (hist as? UiState.Success)?.data ?: emptyList()
        DashboardStats(
            totalVideos = videoList.size,
            totalStorageBytes = videoList.sumOf { it.fileSizeBytes },
            completedCount = historyList.count { it.completed },
            conversionReadyCount = videoList.count { it.needsConversion }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = DashboardStats()
    )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                userId = currentUserId,
                email = userEmail,
                displayName = userDisplayName,
                photoUrl = userPhotoUrl
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortOption(option: VideoSortOption) {
        _sortOption.value = option
    }

    fun updateFormatFilter(format: VideoFormat?) {
        _formatFilter.value = format
    }

    fun toggleViewLayout() {
        _isGridView.value = !_isGridView.value
    }

    fun inspectPickedVideo(uri: Uri) {
        viewModelScope.launch {
            _uploadState.value = UploadUiState.Inspecting(uri)
            storageProvider.inspectSource(uri)
                .onSuccess { inspection ->
                    _uploadState.value = UploadUiState.Ready(uri, inspection)
                }
                .onFailure { err ->
                    _uploadState.value = UploadUiState.Error(
                        err.localizedMessage ?: "Could not inspect selected video."
                    )
                }
        }
    }

    fun clearUploadSelection() {
        _uploadState.value = UploadUiState.Idle
    }

    fun uploadSelectedVideo(
        uri: Uri,
        title: String,
        description: String,
        onUploaded: (String) -> Unit
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _toastEvents.tryEmit("Please enter a video title.")
            return
        }

        viewModelScope.launch {
            _uploadState.value = UploadUiState.Uploading(0.05f, "Copying video to private vault…")
            val saveResult = storageProvider.saveVideo(
                userId = currentUserId,
                sourceUri = uri,
                onProgress = { pct ->
                    val stage = if (pct < 0.88f) "Importing video stream…" else "Extracting thumbnail frame…"
                    _uploadState.value = UploadUiState.Uploading(pct, stage)
                }
            )

            saveResult.fold(
                onSuccess = { asset ->
                    _uploadState.value = UploadUiState.Uploading(0.94f, "Syncing library metadata…")
                    val createResult = repository.createVideoRecord(
                        userId = currentUserId,
                        videoId = asset.videoId,
                        title = cleanTitle.take(140),
                        description = description.trim().take(1000),
                        storageKey = asset.storageKey,
                        thumbnailKey = asset.thumbnailKey,
                        fileSizeBytes = asset.fileSizeBytes,
                        durationMs = asset.durationMs,
                        format = asset.format.name,
                        resolutionLabel = asset.resolutionLabel,
                        needsConversion = asset.needsConversion
                    )
                    createResult.fold(
                        onSuccess = {
                            _uploadState.value = UploadUiState.Idle
                            _toastEvents.tryEmit("Added \"$cleanTitle\" to your library")
                            onUploaded(asset.videoId)
                        },
                        onFailure = { err ->
                            // Roll back local asset if metadata write fails
                            storageProvider.deleteAssets(asset.storageKey, asset.thumbnailKey)
                            val msg = err.localizedMessage ?: "Failed to save video metadata."
                            _uploadState.value = UploadUiState.Error(msg)
                            _toastEvents.tryEmit(msg)
                        }
                    )
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Failed to import video."
                    _uploadState.value = UploadUiState.Error(msg)
                    _toastEvents.tryEmit(msg)
                }
            )
        }
    }

    fun updateVideoMetadata(video: VideoRecord, newTitle: String, newDescription: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            _toastEvents.tryEmit("Title cannot be empty.")
            return
        }
        viewModelScope.launch {
            repository.updateVideoMetadata(
                userId = currentUserId,
                videoId = video.id,
                title = trimmed,
                description = newDescription.trim()
            ).fold(
                onSuccess = { _toastEvents.tryEmit("Updated video details") },
                onFailure = { err -> _toastEvents.tryEmit(err.localizedMessage ?: "Update failed") }
            )
        }
    }

    fun deleteVideo(video: VideoRecord, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteVideo(currentUserId, video.id).fold(
                onSuccess = {
                    storageProvider.deleteAssets(video.storageKey, video.thumbnailKey)
                    _toastEvents.tryEmit("Deleted \"${video.title}\"")
                    onDeleted()
                },
                onFailure = { err ->
                    _toastEvents.tryEmit(err.localizedMessage ?: "Failed to delete video")
                }
            )
        }
    }

    fun recordPlaybackProgress(
        video: VideoRecord,
        positionMs: Long,
        durationMs: Long
    ) {
        val effectiveDuration = if (durationMs > 0L) durationMs else video.durationMs
        val isCompleted = effectiveDuration >= 5000L &&
            (positionMs >= (effectiveDuration * 0.95).toLong() || positionMs >= effectiveDuration - 3000L)

        viewModelScope.launch {
            repository.upsertWatchHistory(
                userId = currentUserId,
                video = video,
                playbackPositionMs = positionMs,
                durationMs = effectiveDuration,
                completed = isCompleted
            )
        }
    }

    fun removeWatchHistoryEntry(videoId: String) {
        viewModelScope.launch {
            repository.deleteWatchHistoryEntry(currentUserId, videoId).fold(
                onSuccess = { _toastEvents.tryEmit("Removed from watch history") },
                onFailure = { err -> _toastEvents.tryEmit(err.localizedMessage ?: "Could not remove entry") }
            )
        }
    }

    fun updateDisplayName(newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) {
            _toastEvents.tryEmit("Display name cannot be empty.")
            return
        }
        viewModelScope.launch {
            repository.updateDisplayName(currentUserId, clean).fold(
                onSuccess = { _toastEvents.tryEmit("Profile updated") },
                onFailure = { err -> _toastEvents.tryEmit(err.localizedMessage ?: "Profile update failed") }
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        viewModelScope.launch { preferencesRepository.setDefaultSpeed(speed) }
    }

    fun setAutoResume(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoResume(enabled) }
    }

    fun conversionInfoFor(format: VideoFormat): ConversionHookInfo =
        storageProvider.evaluateConversionHook(format)

    private companion object {
        const val TAG = "VPlayViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

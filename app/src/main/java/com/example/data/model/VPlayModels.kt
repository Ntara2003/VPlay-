package com.example.data.model

import androidx.annotation.Keep
import com.example.ui.theme.ThemeMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VideoFormat(val label: String, val isBrowserNative: Boolean) {
    MP4("MP4", true),
    WEBM("WebM", true),
    MOV("MOV", true),
    MKV("MKV", false),
    OTHER("Video", false);

    companion object {
        fun fromString(raw: String?): VideoFormat =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER

        fun fromExtensionOrMime(extension: String?, mimeType: String?): VideoFormat {
            val ext = extension?.lowercase()?.trim() ?: ""
            val mime = mimeType?.lowercase()?.trim() ?: ""
            return when {
                ext == "mp4" || ext == "m4v" || mime.contains("mp4") -> MP4
                ext == "webm" || mime.contains("webm") -> WEBM
                ext == "mov" || mime.contains("quicktime") -> MOV
                ext == "mkv" || mime.contains("matroska") -> MKV
                else -> OTHER
            }
        }
    }
}

enum class VideoSortOption(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    TITLE_ASC("Name (A–Z)"),
    TITLE_DESC("Name (Z–A)"),
    SIZE_DESC("Largest file"),
    DURATION_DESC("Longest duration")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val storageKey: String = "",
    val thumbnailKey: String? = null,
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val format: String = VideoFormat.MP4.name,
    val resolutionLabel: String = "",
    val needsConversion: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val videoFormat: VideoFormat
        get() = VideoFormat.fromString(format)
}

@Keep
@IgnoreExtraProperties
data class WatchHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoId: String = "",
    val videoTitle: String = "",
    val thumbnailKey: String? = null,
    val playbackPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val lastWatchedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (playbackPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class DashboardStats(
    val totalVideos: Int = 0,
    val totalStorageBytes: Long = 0L,
    val storageQuotaBytes: Long = 2L * 1024L * 1024L * 1024L, // 2 GB local vault budget
    val completedCount: Int = 0,
    val conversionReadyCount: Int = 0
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoResumeEnabled: Boolean = true
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

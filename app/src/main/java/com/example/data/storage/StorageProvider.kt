package com.example.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class StoredVideoAsset(
    val videoId: String,
    val storageKey: String,
    val thumbnailKey: String?,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val format: VideoFormat,
    val resolutionLabel: String,
    val needsConversion: Boolean,
    val suggestedTitle: String
)

data class ConversionHookInfo(
    val format: VideoFormat,
    val isNativeOnAndroid: Boolean,
    val isWebStreamReady: Boolean,
    val recommendation: String
)

/**
 * Modular StorageProvider interface so the app can seamlessly swap
 * from local private filesystem storage to Firebase Storage, S3, or CDN delivery.
 */
interface StorageProvider {
    val providerName: String
    val maxUploadBytes: Long

    suspend fun inspectSource(uri: Uri): Result<SourceVideoInspection>

    suspend fun saveVideo(
        userId: String,
        sourceUri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Result<StoredVideoAsset>

    fun resolvePlayableUri(storageKey: String): Uri?

    fun resolveThumbnailFile(thumbnailKey: String?): File?

    suspend fun deleteAssets(storageKey: String, thumbnailKey: String?)

    fun evaluateConversionHook(format: VideoFormat): ConversionHookInfo
}

data class SourceVideoInspection(
    val displayName: String,
    val suggestedTitle: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val format: VideoFormat,
    val resolutionLabel: String,
    val needsConversion: Boolean
)

class LocalVideoStorageProvider(
    private val context: Context,
    override val maxUploadBytes: Long = 500L * 1024L * 1024L // 500 MB per file limit
) : StorageProvider {

    override val providerName: String = "LocalPrivateVault (StorageProvider)"

    private val appContext = context.applicationContext
    private val rootDir: File
        get() = File(appContext.filesDir, "vplay_vault").apply { mkdirs() }

    private fun safeSegment(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        require(cleaned.isNotBlank() && !cleaned.contains("..")) { "Invalid path segment" }
        return cleaned
    }

    override suspend fun inspectSource(uri: Uri): Result<SourceVideoInspection> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val mimeType = resolver.getType(uri)
            var fileName = "video_${System.currentTimeMillis()}.mp4"
            var fileSize = 0L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) fileSize = cursor.getLong(sizeIdx)
                    }
                }

            val ext = fileName.substringAfterLast('.', "").lowercase()
            val format = VideoFormat.fromExtensionOrMime(ext, mimeType)

            var durationMs = 0L
            var width = 0
            var height = 0
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(appContext, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
            } finally {
                runCatching { retriever.release() }
            }

            if (fileSize <= 0L) {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) fileSize = afd.length
                }
            }

            require(fileSize <= maxUploadBytes) {
                "File exceeds the ${maxUploadBytes / (1024 * 1024)} MB upload limit."
            }

            val resolution = formatResolutionLabel(width, height)
            val suggestedTitle = fileName.substringBeforeLast('.').ifBlank { "Untitled Video" }.take(140)

            SourceVideoInspection(
                displayName = fileName,
                suggestedTitle = suggestedTitle,
                fileSizeBytes = fileSize.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                format = format,
                resolutionLabel = resolution,
                needsConversion = format == VideoFormat.MKV || format == VideoFormat.OTHER
            )
        }
    }

    override suspend fun saveVideo(
        userId: String,
        sourceUri: Uri,
        onProgress: (Float) -> Unit
    ): Result<StoredVideoAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUid = safeSegment(userId)
            val inspection = inspectSource(sourceUri).getOrThrow()

            val videoId = UUID.randomUUID().toString().replace("-", "").take(24)
            val ext = when (inspection.format) {
                VideoFormat.MP4 -> "mp4"
                VideoFormat.WEBM -> "webm"
                VideoFormat.MOV -> "mov"
                VideoFormat.MKV -> "mkv"
                VideoFormat.OTHER -> "mp4"
            }

            val userVideosDir = File(rootDir, "users/$safeUid/videos").apply { mkdirs() }
            val userThumbsDir = File(rootDir, "users/$safeUid/thumbnails").apply { mkdirs() }

            val storageKey = "users/$safeUid/videos/$videoId.$ext"
            val destVideoFile = File(rootDir, storageKey)

            // Guard against path traversal
            require(destVideoFile.canonicalPath.startsWith(userVideosDir.canonicalPath)) {
                "Unsafe storage path rejected"
            }

            val resolver = appContext.contentResolver
            var copiedBytes = 0L
            val totalExpected = inspection.fileSizeBytes.coerceAtLeast(1L)

            resolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destVideoFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        copiedBytes += bytesRead
                        require(copiedBytes <= maxUploadBytes) {
                            "File exceeds the ${maxUploadBytes / (1024 * 1024)} MB upload limit."
                        }
                        output.write(buffer, 0, bytesRead)
                        onProgress((copiedBytes.toFloat() / totalExpected.toFloat()).coerceIn(0.05f, 0.88f))
                    }
                    output.flush()
                }
            } ?: error("Unable to open selected video stream.")

            val finalFileSize = destVideoFile.length()

            // Extract frame thumbnail & confirm duration from copied local file
            var finalDurationMs = inspection.durationMs
            var finalResolution = inspection.resolutionLabel
            var thumbnailKey: String? = null

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(destVideoFile.absolutePath)
                if (finalDurationMs <= 0L) {
                    finalDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                }
                if (finalResolution.isBlank()) {
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    finalResolution = formatResolutionLabel(w, h)
                }

                val seekUs = if (finalDurationMs > 2000L) (finalDurationMs * 150L) else 0L
                val frame = retriever.getFrameAtTime(seekUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                if (frame != null) {
                    val thumbRelKey = "users/$safeUid/thumbnails/$videoId.jpg"
                    val thumbFile = File(rootDir, thumbRelKey)
                    if (thumbFile.canonicalPath.startsWith(userThumbsDir.canonicalPath)) {
                        FileOutputStream(thumbFile).use { out ->
                            frame.compress(Bitmap.CompressFormat.JPEG, 85, out)
                        }
                        frame.recycle()
                        thumbnailKey = thumbRelKey
                    }
                }
            } catch (_: Exception) {
                // Thumbnail extraction is best-effort; playback still works if codec lacks frame preview
            } finally {
                runCatching { retriever.release() }
            }

            onProgress(1f)

            StoredVideoAsset(
                videoId = videoId,
                storageKey = storageKey,
                thumbnailKey = thumbnailKey,
                fileSizeBytes = finalFileSize,
                durationMs = finalDurationMs.coerceAtLeast(0L),
                format = inspection.format,
                resolutionLabel = finalResolution,
                needsConversion = inspection.needsConversion,
                suggestedTitle = inspection.suggestedTitle
            )
        }
    }

    override fun resolvePlayableUri(storageKey: String): Uri? {
        if (storageKey.isBlank() || storageKey.contains("..")) return null
        val file = File(rootDir, storageKey)
        return if (file.exists() && file.canonicalPath.startsWith(rootDir.canonicalPath)) {
            Uri.fromFile(file)
        } else null
    }

    override fun resolveThumbnailFile(thumbnailKey: String?): File? {
        if (thumbnailKey.isNullOrBlank() || thumbnailKey.contains("..")) return null
        val file = File(rootDir, thumbnailKey)
        return if (file.exists() && file.canonicalPath.startsWith(rootDir.canonicalPath)) {
            file
        } else null
    }

    override suspend fun deleteAssets(storageKey: String, thumbnailKey: String?): Unit = withContext(Dispatchers.IO) {
        if (storageKey.isNotBlank() && !storageKey.contains("..")) {
            val videoFile = File(rootDir, storageKey)
            if (videoFile.exists() && videoFile.canonicalPath.startsWith(rootDir.canonicalPath)) {
                videoFile.delete()
            }
        }
        if (!thumbnailKey.isNullOrBlank() && !thumbnailKey.contains("..")) {
            val thumbFile = File(rootDir, thumbnailKey)
            if (thumbFile.exists() && thumbFile.canonicalPath.startsWith(rootDir.canonicalPath)) {
                thumbFile.delete()
            }
        }
    }

    override fun evaluateConversionHook(format: VideoFormat): ConversionHookInfo {
        return when (format) {
            VideoFormat.MKV -> ConversionHookInfo(
                format = format,
                isNativeOnAndroid = true,
                isWebStreamReady = false,
                recommendation = "MKV plays smoothly in VPlay's ExoPlayer engine. Flagged conversion-ready (H.264/AAC MP4 remux) for future web/CDN delivery."
            )
            VideoFormat.MP4, VideoFormat.WEBM -> ConversionHookInfo(
                format = format,
                isNativeOnAndroid = true,
                isWebStreamReady = true,
                recommendation = "${format.label} is ready for both local playback and progressive HTTP range streaming."
            )
            VideoFormat.MOV -> ConversionHookInfo(
                format = format,
                isNativeOnAndroid = true,
                isWebStreamReady = true,
                recommendation = "MOV container supported natively in VPlay. H.264/AAC tracks stream across most platforms."
            )
            VideoFormat.OTHER -> ConversionHookInfo(
                format = format,
                isNativeOnAndroid = true,
                isWebStreamReady = false,
                recommendation = "Non-standard container detected; flagged conversion-ready for cloud transcoding."
            )
        }
    }

    private fun formatResolutionLabel(width: Int, height: Int): String {
        val minDim = minOf(width, height)
        val maxDim = maxOf(width, height)
        return when {
            maxDim >= 3840 || minDim >= 2160 -> "4K"
            minDim >= 1440 -> "1440p"
            minDim >= 1080 -> "1080p"
            minDim >= 720 -> "720p"
            minDim >= 480 -> "480p"
            minDim > 0 -> "${minDim}p"
            else -> ""
        }
    }
}

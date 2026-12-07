package com.example.data.repository

import com.example.data.model.UserProfile
import com.example.data.model.VideoRecord
import com.example.data.model.WatchHistoryEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VPlayRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing VPlay data.")

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeVideos(userId: String): Flow<List<VideoRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/videos"
        emitAll(
            db.collection("users").document(uid).collection("videos")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWatchHistory(userId: String): Flow<List<WatchHistoryEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/watchHistory"
        emitAll(
            db.collection("users").document(uid).collection("watchHistory")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchHistoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastWatchedAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        email: String,
        displayName: String,
        photoUrl: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            val safeName = displayName.trim().ifBlank { "VPlay Creator" }.take(100)
            val safeEmail = email.trim().take(254)
            val safePhoto = photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)

            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "email" to safeEmail,
                    "displayName" to (existing.getString("displayName")?.takeIf { it.isNotBlank() } ?: safeName),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safePhoto != null) updates["photoUrl"] = safePhoto
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDisplayName(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            val safeName = displayName.trim().take(100)
            require(safeName.isNotEmpty()) { "Display name cannot be empty." }
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createVideoRecord(
        userId: String,
        videoId: String,
        title: String,
        description: String,
        storageKey: String,
        thumbnailKey: String?,
        fileSizeBytes: Long,
        durationMs: Long,
        format: String,
        resolutionLabel: String,
        needsConversion: Boolean
    ): Result<Unit> {
        val path = "users/$userId/videos/$videoId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            require(videoId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "Invalid video ID" }
            val safeTitle = title.trim().take(140)
            require(safeTitle.isNotEmpty()) { "Title cannot be empty." }
            val safeDesc = description.trim().take(1000)

            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "description" to safeDesc,
                "storageKey" to storageKey.take(300),
                "thumbnailKey" to thumbnailKey?.takeIf { it.isNotBlank() }?.take(300),
                "fileSizeBytes" to fileSizeBytes.coerceIn(0L, 2147483648L),
                "durationMs" to durationMs.coerceIn(0L, 86400000L),
                "format" to format,
                "resolutionLabel" to resolutionLabel.take(32),
                "needsConversion" to needsConversion,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("users").document(uid)
                .collection("videos").document(videoId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVideoMetadata(
        userId: String,
        videoId: String,
        title: String,
        description: String
    ): Result<Unit> {
        val path = "users/$userId/videos/$videoId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            val safeTitle = title.trim().take(140)
            require(safeTitle.isNotEmpty()) { "Title cannot be empty." }
            val safeDesc = description.trim().take(1000)

            db.collection("users").document(uid)
                .collection("videos").document(videoId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "description" to safeDesc,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            // Also keep cached videoTitle in watchHistory in sync if entry exists
            val historyRef = db.collection("users").document(uid)
                .collection("watchHistory").document(videoId)
            val historySnap = historyRef.get().await()
            if (historySnap.exists()) {
                historyRef.update(
                    mapOf(
                        "videoTitle" to safeTitle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVideo(userId: String, videoId: String): Result<Unit> {
        val path = "users/$userId/videos/$videoId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            db.collection("users").document(uid)
                .collection("videos").document(videoId)
                .delete()
                .await()

            // Clean up associated watch history entry if it exists
            val historyRef = db.collection("users").document(uid)
                .collection("watchHistory").document(videoId)
            if (historyRef.get().await().exists()) {
                historyRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertWatchHistory(
        userId: String,
        video: VideoRecord,
        playbackPositionMs: Long,
        durationMs: Long,
        completed: Boolean
    ): Result<Unit> {
        val path = "users/$userId/watchHistory/${video.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            require(video.id.isNotBlank()) { "Video ID is required." }

            val safePos = playbackPositionMs.coerceIn(0L, 86400000L)
            val safeDur = durationMs.coerceIn(0L, 86400000L)
            val safeTitle = video.title.trim().ifBlank { "Untitled Video" }.take(140)
            val safeThumb = video.thumbnailKey?.takeIf { it.isNotBlank() }?.take(300)

            val docRef = db.collection("users").document(uid)
                .collection("watchHistory").document(video.id)
            val existing = docRef.get().await()

            if (existing.exists()) {
                val updates = mapOf(
                    "videoTitle" to safeTitle,
                    "thumbnailKey" to safeThumb,
                    "playbackPositionMs" to safePos,
                    "durationMs" to safeDur,
                    "completed" to completed,
                    "lastWatchedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "videoId" to video.id,
                    "videoTitle" to safeTitle,
                    "thumbnailKey" to safeThumb,
                    "playbackPositionMs" to safePos,
                    "durationMs" to safeDur,
                    "completed" to completed,
                    "lastWatchedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWatchHistoryEntry(userId: String, videoId: String): Result<Unit> {
        val path = "users/$userId/watchHistory/$videoId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            db.collection("users").document(uid)
                .collection("watchHistory").document(videoId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

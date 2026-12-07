package com.example

import com.example.data.model.VideoFormat
import com.example.data.model.WatchHistoryEntry
import com.example.ui.util.formatBytes
import com.example.ui.util.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:45", formatDuration(45_000L))
        assertEquals("2:05", formatDuration(125_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun formatBytes_scalesCleanly() {
        assertEquals("0 B", formatBytes(0L))
        assertEquals("512 B", formatBytes(512L))
        assertEquals("2 KB", formatBytes(2048L))
        assertEquals("1.5 MB", formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("1.00 GB", formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun videoFormat_detectsExtensionsAndMimes() {
        assertEquals(VideoFormat.MP4, VideoFormat.fromExtensionOrMime("mp4", null))
        assertEquals(VideoFormat.WEBM, VideoFormat.fromExtensionOrMime("webm", "video/webm"))
        assertEquals(VideoFormat.MOV, VideoFormat.fromExtensionOrMime("mov", "video/quicktime"))
        assertEquals(VideoFormat.MKV, VideoFormat.fromExtensionOrMime("mkv", "video/x-matroska"))
        assertTrue(VideoFormat.MP4.isBrowserNative)
        assertFalse(VideoFormat.MKV.isBrowserNative)
        assertEquals(VideoFormat.OTHER, VideoFormat.fromString("UNKNOWN_FUTURE_FORMAT"))
    }

    @Test
    fun watchHistory_progressFractionClamped() {
        val entry = WatchHistoryEntry(playbackPositionMs = 30_000L, durationMs = 120_000L)
        assertEquals(0.25f, entry.progressFraction, 0.001f)

        val zeroDur = WatchHistoryEntry(playbackPositionMs = 5_000L, durationMs = 0L)
        assertEquals(0f, zeroDur.progressFraction, 0.001f)
    }
}

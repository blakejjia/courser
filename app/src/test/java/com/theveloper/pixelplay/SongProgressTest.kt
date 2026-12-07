package com.theveloper.pixelplay

import com.theveloper.pixelplay.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongProgressTest {

    private fun createSong(
        durationMs: Long = 100_000L,
        resumePositionMs: Long = 0L,
        isCompleted: Boolean = false
    ): Song {
        return Song.emptySong().copy(
            id = "test_song_1",
            title = "Lesson 1",
            artist = "Teacher",
            album = "Course 101",
            duration = durationMs,
            resumePositionMs = resumePositionMs,
            isCompleted = isCompleted
        )
    }

    @Test
    fun unplayedSong_isNotCompleted_andHasZeroPercentage() {
        val song = createSong(durationMs = 100_000L, resumePositionMs = 0L, isCompleted = false)
        assertFalse(song.isCompletedTrack)
        assertEquals(0f, song.playbackPercentage, 0.001f)
        assertEquals(0, song.playbackProgressPercent)
    }

    @Test
    fun songPlayedOver90Percent_isTreatedAsCompleted() {
        // 93% played
        val song = createSong(durationMs = 100_000L, resumePositionMs = 93_000L, isCompleted = false)
        assertTrue(song.isCompletedTrack)
        assertEquals(1.0f, song.playbackPercentage, 0.001f)
        assertEquals(100, song.playbackProgressPercent)
    }

    @Test
    fun songReListenedTo40Percent_revertsFromCompletedTo40Percent() {
        // Previously completed (isCompleted = true), but user re-listens to 40%
        val song = createSong(durationMs = 100_000L, resumePositionMs = 40_000L, isCompleted = true)
        assertFalse(song.isCompletedTrack)
        assertEquals(0.40f, song.playbackPercentage, 0.001f)
        assertEquals(40, song.playbackProgressPercent)
    }

    @Test
    fun completedSongWithZeroResumePosition_isTreatedAsCompleted() {
        // e.g. Ended naturally where resume position was cleared to 0
        val song = createSong(durationMs = 100_000L, resumePositionMs = 0L, isCompleted = true)
        assertTrue(song.isCompletedTrack)
        assertEquals(1.0f, song.playbackPercentage, 0.001f)
        assertEquals(100, song.playbackProgressPercent)
    }

    @Test
    fun songAt89Percent_isNotCompleted() {
        val song = createSong(durationMs = 100_000L, resumePositionMs = 89_000L, isCompleted = false)
        assertFalse(song.isCompletedTrack)
        assertEquals(0.89f, song.playbackPercentage, 0.001f)
        assertEquals(89, song.playbackProgressPercent)
    }

    @Test
    fun playbackStartPositionMs_forInProgressSong_resumesFromSavedPosition() {
        val song = createSong(durationMs = 100_000L, resumePositionMs = 42_000L, isCompleted = false)
        assertEquals(42_000L, song.playbackStartPositionMs)
    }

    @Test
    fun playbackStartPositionMs_forFinishedSong_startsFromZero() {
        // Played past the 90% completion threshold.
        val song = createSong(durationMs = 100_000L, resumePositionMs = 95_000L, isCompleted = false)
        assertEquals(0L, song.playbackStartPositionMs)
    }

    @Test
    fun playbackStartPositionMs_forCompletedSongWithClearedPosition_startsFromZero() {
        val song = createSong(durationMs = 100_000L, resumePositionMs = 0L, isCompleted = true)
        assertEquals(0L, song.playbackStartPositionMs)
    }

    @Test
    fun playbackStartPositionMs_forUnplayedSong_startsFromZero() {
        val song = createSong(durationMs = 100_000L, resumePositionMs = 0L, isCompleted = false)
        assertEquals(0L, song.playbackStartPositionMs)
    }

    @Test
    fun resolveCoursePlaylistId_withExplicitFallback_returnsFallback() {
        val song = createSong().copy(path = "/storage/emulated/0/Courses/Spanish/Lesson1.mp3")
        val playlistId = song.resolveCoursePlaylistId("custom_playlist_id")
        assertEquals("custom_playlist_id", playlistId)
    }

    @Test
    fun resolveCoursePlaylistId_fromPath_returnsFolderPlaylist() {
        val song = createSong().copy(path = "/storage/emulated/0/Courses/Spanish/Lesson1.mp3")
        val playlistId = song.resolveCoursePlaylistId()
        assertTrue(playlistId.startsWith("folder_playlist:"))
    }

    @Test
    fun resolveCoursePlaylistId_emptyPath_returnsDefault() {
        val song = createSong().copy(path = "")
        val playlistId = song.resolveCoursePlaylistId()
        assertEquals(com.theveloper.pixelplay.data.database.CourseProgressEntity.DEFAULT_PLAYLIST_ID, playlistId)
    }
}

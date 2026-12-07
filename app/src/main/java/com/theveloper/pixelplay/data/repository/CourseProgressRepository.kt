package com.theveloper.pixelplay.data.repository

import com.theveloper.pixelplay.data.database.CourseProgressDao
import com.theveloper.pixelplay.data.database.CourseProgressEntity
import com.theveloper.pixelplay.data.database.EngagementDao
import com.theveloper.pixelplay.data.database.SongEngagementEntity
import com.theveloper.pixelplay.data.model.SearchResultItem
import com.theveloper.pixelplay.data.model.Song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for reading and writing course-level learning progress.
 *
 * A "course" in Courser is any folder (local or cloud) or playlist that
 * the user treats as a learning unit. This repository tracks:
 *  - Which lesson is currently in progress and at what position
 *  - When the user last studied ("2 days ago")
 *  - How many lessons have been completed (for the % progress bar)
 */
@Singleton
class CourseProgressRepository @Inject constructor(
    private val courseProgressDao: CourseProgressDao,
    private val engagementDao: EngagementDao,
) {
    companion object {
        private const val TAG = "CourseProgressRepo"
        /** Mark a track completed when this fraction of its duration has been heard. */
        const val COMPLETION_THRESHOLD = 0.90f
    }

    // ── Observe ───────────────────────────────────────────────────────────────

    fun observeProgress(courseId: String): Flow<CourseProgressEntity?> =
        courseProgressDao.observeProgress(courseId)

    fun observeAllProgress(): Flow<List<CourseProgressEntity>> =
        courseProgressDao.observeAllProgress()

    suspend fun getProgress(courseId: String): CourseProgressEntity? =
        courseProgressDao.getProgress(courseId)

    suspend fun findProgress(courseId: String, courseName: String = ""): CourseProgressEntity? =
        courseProgressDao.findProgress(courseId, courseName)

    /**
     * Resolves the starting song and starting position (ms) to resume a course.
     *
     * The course always resumes from the *last played* song — never from the first
     * unplayed one, because lessons may be listened to out of order and unplayed
     * tracks earlier in the list must not pull the user back to the front.
     *
     * The course cursor is authoritative (it is course-scoped and stores the exact
     * position). When it is missing, the most recently played track is resolved
     * from the per-song engagement timestamps.
     *
     * If the last played song is already finished, playback advances to the
     * following song in course order and starts from 0ms.
     */
    suspend fun resolveCourseResume(
        courseId: String,
        courseName: String,
        songs: List<Song>
    ): Pair<Song, Long> {
        if (songs.isEmpty()) return Song.emptySong() to 0L

        val engagements = getSongEngagements(songs.map { it.id })
        val progress = findProgress(courseId, courseName)

        // 1. Course cursor: the song the user last listened to within this course.
        val cursorSong = progress?.currentSongId?.let { cursorSongId ->
            songs.firstOrNull { it.id == cursorSongId }
        }

        // 2. No cursor: fall back to the most recently played song, ignoring any
        //    unplayed tracks that happen to sit earlier in the course.
        val lastPlayedSong = cursorSong ?: songs
            .mapNotNull { song ->
                engagements[song.id]
                    ?.takeIf { it.lastPlayedTimestamp > 0L }
                    ?.let { engagement -> song to engagement.lastPlayedTimestamp }
            }
            .maxByOrNull { (_, lastPlayedTimestamp) -> lastPlayedTimestamp }
            ?.first

        if (lastPlayedSong == null) {
            // Nothing has ever been played in this course: start from the top.
            return songs.first() to 0L
        }

        val lastPlayedIndex = songs.indexOfFirst { it.id == lastPlayedSong.id }
        val engagement = engagements[lastPlayedSong.id]
        val lastPositionMs = if (cursorSong != null) {
            progress.currentPositionMs.coerceAtLeast(0L)
        } else {
            engagement?.lastResumePositionMs?.coerceAtLeast(0L) ?: 0L
        }

        return if (isTrackFinished(lastPlayedSong, engagement, lastPositionMs)) {
            val nextIndex = (lastPlayedIndex + 1) % songs.size
            songs[nextIndex] to 0L
        } else {
            lastPlayedSong to lastPositionMs
        }
    }

    private fun isTrackFinished(
        song: Song,
        engagement: SongEngagementEntity?,
        positionMs: Long
    ): Boolean {
        if (engagement?.isCompleted == true) return true
        val durationMs = song.duration
        if (durationMs <= 0L) return false
        val thresholdMs = (durationMs * COMPLETION_THRESHOLD).toLong()
        return positionMs >= thresholdMs || (durationMs - positionMs) <= 5_000L
    }

    suspend fun getRecentlyPlayedCourses(limit: Int = 10): List<CourseProgressEntity> =
        courseProgressDao.getRecentlyPlayedCourses(limit)

    suspend fun getResumePosition(songId: String): Long? =
        engagementDao.getResumePosition(songId)

    suspend fun getSongEngagement(songId: String): SongEngagementEntity? =
        engagementDao.getEngagement(songId)

    suspend fun getSongEngagements(songIds: List<String>): Map<String, SongEngagementEntity> {
        if (songIds.isEmpty()) return emptyMap()
        return try {
            engagementDao.getEngagementsForSongs(songIds).associateBy { it.songId }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to load song engagements")
            emptyMap()
        }
    }

    fun observeSongEngagements(songIds: List<String>): Flow<Map<String, SongEngagementEntity>> {
        if (songIds.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyMap())
        return engagementDao.observeEngagementsForSongs(songIds).map { list -> list.associateBy { it.songId } }
    }

    /**
     * Enriches a list of [Song]s with their individual learning progress,
     * including last played timestamp, resume position in ms, and completion status.
     */
    suspend fun enrichSongsWithProgress(songs: List<Song>): List<Song> {
        if (songs.isEmpty()) return songs
        val engagements = getSongEngagements(songs.map { it.id })
        return enrichSongsWithEngagements(songs, engagements)
    }

    fun enrichSongsWithEngagements(songs: List<Song>, engagements: Map<String, SongEngagementEntity>): List<Song> {
        if (songs.isEmpty() || engagements.isEmpty()) return songs
        return songs.map { song ->
            val engagement = engagements[song.id]
            if (engagement != null) {
                song.copy(
                    lastPlayedAt = engagement.lastPlayedTimestamp.takeIf { it > 0L },
                    resumePositionMs = engagement.lastResumePositionMs,
                    isCompleted = engagement.isCompleted
                )
            } else {
                song
            }
        }
    }

    suspend fun enrichSongWithProgress(song: Song): Song {
        val engagement = getSongEngagement(song.id) ?: return song
        return song.copy(
            lastPlayedAt = engagement.lastPlayedTimestamp.takeIf { it > 0L },
            resumePositionMs = engagement.lastResumePositionMs,
            isCompleted = engagement.isCompleted
        )
    }

    /**
     * Reactively enriches a static or in-memory list of [Song]s with their latest
     * [resumePositionMs] and [isCompleted] by observing [EngagementDao].
     * Whenever progress changes in Room, this Flow emits an updated list.
     */
    fun observeEnrichedSongs(songs: List<Song>): Flow<List<Song>> {
        if (songs.isEmpty()) return flowOf(emptyList())
        val songIds = songs.map { it.id }
        return observeSongEngagements(songIds).map { engagements ->
            enrichSongsWithEngagements(songs, engagements)
        }
    }

    /**
     * Reactively transforms a [Flow] of [List<Song>] by piping every emitted song list
     * through Room [observeSongEngagements]. Any subsequent progress writes for those songs
     * will trigger a new emission with fresh progress fields.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun enrichSongsFlow(songsFlow: Flow<List<Song>>): Flow<List<Song>> {
        return songsFlow.flatMapLatest { songs ->
            observeEnrichedSongs(songs)
        }
    }

    /**
     * Reactively enriches search results with latest per-track progress for all [SearchResultItem.SongItem]s.
     */
    fun enrichSearchResults(
        items: List<SearchResultItem>,
        engagements: Map<String, SongEngagementEntity>
    ): List<SearchResultItem> {
        if (items.isEmpty() || engagements.isEmpty()) return items
        return items.map { item ->
            if (item is SearchResultItem.SongItem) {
                val engagement = engagements[item.song.id]
                if (engagement != null) {
                    SearchResultItem.SongItem(
                        item.song.copy(
                            lastPlayedAt = engagement.lastPlayedTimestamp.takeIf { it > 0L },
                            resumePositionMs = engagement.lastResumePositionMs,
                            isCompleted = engagement.isCompleted
                        )
                    )
                } else item
            } else item
        }
    }

    // ── Write: cursor update (call on pause / track-change / 30s heartbeat) ──

    /**
     * Save just the per-track resume bookmark in [EngagementDao].
     */
    suspend fun saveTrackResumePosition(songId: String, positionMs: Long, durationMs: Long = 0L) {
        val nowMs = System.currentTimeMillis()
        val isCompleted = durationMs > 0L && isCompletionThresholdReached(positionMs, durationMs)
        try {
            engagementDao.updateResumePosition(
                songId = songId,
                positionMs = positionMs,
                timestamp = nowMs,
                isCompleted = isCompleted,
            )
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to save track resume position for songId=%s", songId)
        }
    }

    /**
     * Persist the user's current playback position within a course.
     * Also persists a per-track resume bookmark in [EngagementDao].
     *
     * Call this on:
     *  - Pause / audio-focus loss
     *  - Track change (write position of the *outgoing* track)
     *  - Every 30 s while playing (heartbeat for force-kill protection)
     *  - App going to background (onStop)
     */
    suspend fun saveCursor(
        courseId: String,
        courseType: String,
        courseName: String,
        songId: String,
        positionMs: Long,
        songDurationMs: Long,
        songTitle: String,
        totalSongs: Int,
        songIds: List<String> = emptyList(), // pass to refresh completedCount
        refreshCompleted: Boolean = true,
    ) {
        val nowMs = System.currentTimeMillis()
        try {
            // Update the course-level cursor
            courseProgressDao.updateCursor(
                courseId = courseId,
                courseType = courseType,
                courseName = courseName,
                songId = songId,
                positionMs = positionMs,
                songDurationMs = songDurationMs,
                songTitle = songTitle,
                totalSongs = totalSongs,
                nowMs = nowMs,
            )

            // Update the per-track resume bookmark
            val isCompleted = songDurationMs > 0L && isCompletionThresholdReached(positionMs, songDurationMs)
            engagementDao.updateResumePosition(
                songId = songId,
                positionMs = positionMs,
                timestamp = nowMs,
                isCompleted = isCompleted,
            )

            // If we have the full song list, refresh the completed count
            if (refreshCompleted && songIds.isNotEmpty()) {
                refreshCompletedCount(courseId, songIds)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to save course cursor for courseId=%s", courseId)
        }
    }

    // ── Write: completion ──────────────────────────────────────────────────────

    /**
     * Mark a track as completed and update the course progress accordingly.
     *
     * @param songId        The finished lesson's ID.
     * @param totalDurationMs The track's full duration (for net_listened_ms accounting).
     * @param netListenedMs Actual ms heard this session.
     * @param courseId      The course this lesson belongs to (optional — skips course update if null).
     * @param songIds       All song IDs in the course (for recomputing completedSongsCount).
     */
    suspend fun markTrackCompleted(
        songId: String,
        totalDurationMs: Long,
        netListenedMs: Long,
        courseId: String? = null,
        songIds: List<String> = emptyList(),
    ) {
        val nowMs = System.currentTimeMillis()
        try {
            engagementDao.markCompleted(
                songId = songId,
                totalDurationMs = totalDurationMs,
                timestamp = nowMs,
                netListenedMs = netListenedMs,
            )
            Timber.tag(TAG).d("Marked song %s as completed", songId)

            if (courseId != null && songIds.isNotEmpty()) {
                refreshCompletedCount(courseId, songIds)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to mark track %s completed", songId)
        }
    }

    /**
     * Recomputes and persists [CourseProgressEntity.completedSongsCount] for [courseId]
     * by querying [EngagementDao] for all completed song IDs in [songIds].
     */
    suspend fun refreshCompletedCount(courseId: String, songIds: List<String>) {
        if (songIds.isEmpty()) return
        try {
            val completed = engagementDao.countCompletedInList(songIds)
            courseProgressDao.updateCompletedCount(courseId, completed)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to refresh completed count for courseId=%s", courseId)
        }
    }

    /**
     * Returns true if the given position exceeds the completion threshold for the duration.
     * Use this to decide when to call [markTrackCompleted].
     */
    fun isCompletionThresholdReached(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        return (positionMs.toFloat() / durationMs) >= COMPLETION_THRESHOLD
    }

    // ── Cleanup ───────────────────────────────────────────────────────────────

    suspend fun deleteProgress(courseId: String) =
        courseProgressDao.deleteProgress(courseId)

    suspend fun clearAll() =
        courseProgressDao.clearAll()
}

/**
 * Extension on [Flow<List<Song>>] to easily append real-time progress enrichment.
 */
fun Flow<List<Song>>.withProgress(courseProgressRepository: CourseProgressRepository): Flow<List<Song>> =
    courseProgressRepository.enrichSongsFlow(this)


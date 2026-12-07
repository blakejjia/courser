package com.theveloper.pixelplay.data.ai

import com.theveloper.pixelplay.data.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class AiReorderResult(
    val orderedSongIds: List<String>,
    val cleanedTitles: Map<String, String> = emptyMap()
)

@Singleton
class AiPlaylistReorderService @Inject constructor(
    private val aiHandler: AiHandler,
    private val json: Json
) {
    suspend fun reorderSongs(songs: List<Song>): Result<AiReorderResult> {
        if (songs.size <= 1) {
            return Result.success(AiReorderResult(songs.map { it.id }))
        }

        return try {
            val syntheticIds = buildSyntheticIdMap(songs)
            val songPayload = songs.mapIndexed { index, s ->
                val cleanTitle = s.title.replace("\"", "'").take(100)
                """{"id":"s${index + 1}","name":"$cleanTitle"}"""
            }.joinToString(",", prefix = "[", postfix = "]")

            val prompt = """
                Analyze the following list of audio tracks or course lessons, determine their most logical sequential order, and clean up messy audio/lesson titles.
                For each track:
                - Provide a 1-based integer 'rank' reflecting its sequential position.
                - Provide a 'cleaned_title' removing extraneous platform tags (e.g., "[Bilibili]", "[Coursera]"), resolution/format tags ("1080p", "HD"), download hashes, and file extensions, while preserving lesson numbering and clean topic names.

                Input tracks:
                $songPayload

                Output Format:
                {"s1": {"rank": 1, "cleaned_title": "01 - Introduction"}, "s2": {"rank": 2, "cleaned_title": "02 - Basics"}}
            """.trimIndent()

            val rawResponse = aiHandler.generateContent(
                prompt = prompt,
                type = AiSystemPromptType.COURSE_REORDER,
                temperature = 0.1f
            )

            val (parsedRanks, parsedTitles) = parseRanksAndTitles(rawResponse)
            if (parsedRanks.isEmpty()) {
                throw IllegalStateException("AI returned an empty or unparseable reorder response.")
            }

            val resolvedRanks = resolveReturnedKeys(
                returned = parsedRanks,
                syntheticIds = syntheticIds,
                songs = songs
            )
            if (resolvedRanks.isEmpty()) {
                throw IllegalStateException("AI returned track IDs that did not match any song in this playlist.")
            }
            val resolvedTitles = resolveReturnedKeys(
                returned = parsedTitles,
                syntheticIds = syntheticIds,
                songs = songs
            )

            // Sort original songs by rank; unranked songs keep their original relative order at the end
            val sortedSongIds = songs.mapIndexed { originalIndex, song ->
                val rank = resolvedRanks[song.id] ?: (10000 + originalIndex)
                Pair(song.id, rank)
            }.sortedWith(compareBy({ it.second }))
             .map { it.first }

            Result.success(AiReorderResult(sortedSongIds, resolvedTitles))
        } catch (e: Exception) {
            Timber.e(e, "Failed to reorder playlist with AI")
            Result.failure(e)
        }
    }

    internal fun parseRanks(rawResponse: String): Map<String, Int> {
        return parseRanksAndTitles(rawResponse).first
    }

    suspend fun cleanSongTitles(songs: List<Song>): Result<Map<String, String>> {
        if (songs.isEmpty()) {
            return Result.success(emptyMap())
        }

        return try {
            val syntheticIds = buildSyntheticIdMap(songs)
            val songPayload = songs.mapIndexed { index, s ->
                val cleanTitle = s.title.replace("\"", "'").take(100)
                """{"id":"s${index + 1}","name":"$cleanTitle"}"""
            }.joinToString(",", prefix = "[", postfix = "]")

            val prompt = """
                Analyze the following list of audio tracks or course lessons and clean up messy audio/lesson titles.
                For each track:
                - Provide a 'cleaned_title' removing extraneous platform tags (e.g., "[Bilibili]", "[Coursera]"), resolution/format tags ("1080p", "HD"), download hashes, and file extensions, while preserving lesson numbering and clean topic names.
                - Do NOT change track order or ranks; only clean up their titles.

                Input tracks:
                $songPayload

                Output Format:
                {"s1": "01 - Introduction", "s2": "02 - Basics"}
            """.trimIndent()

            val rawResponse = aiHandler.generateContent(
                prompt = prompt,
                type = AiSystemPromptType.COURSE_RENAME,
                temperature = 0.1f
            )

            val parsedTitles = parseCleanedTitlesOnly(rawResponse)
            if (parsedTitles.isEmpty()) {
                throw IllegalStateException("AI returned an empty or unparseable rename response.")
            }

            val resolvedTitles = resolveReturnedKeys(
                returned = parsedTitles,
                syntheticIds = syntheticIds,
                songs = songs
            )
            if (resolvedTitles.isEmpty()) {
                throw IllegalStateException("AI returned track IDs that did not match any song in this playlist.")
            }

            Result.success(resolvedTitles)
        } catch (e: Exception) {
            Timber.e(e, "Failed to clean song titles with AI")
            Result.failure(e)
        }
    }

    internal fun parseCleanedTitlesOnly(rawResponse: String): Map<String, String> {
        val cleaned = AiResponseCleaner.cleanJsonResponse(rawResponse)
        val jsonText = cleaned.jsonPayload()

        val titleMap = mutableMapOf<String, String>()
        parseJsonEntries(jsonText).forEach { (id, value) ->
            val title = when (value) {
                is JsonObject -> value.stringOrNull("cleaned_title")
                    ?: value.stringOrNull("title")
                    ?: value.stringOrNull("name")
                is JsonPrimitive -> value.contentOrNull
                else -> null
            }
            if (!title.isNullOrBlank()) {
                titleMap[id] = title.trim()
            }
        }

        if (titleMap.isEmpty()) {
            // Some models answer with a plain ordered array of titles
            // (["01 - Intro", "02 - Basics"]) instead of the requested id mapping.
            val orderedTitles = parseJsonStringArray(jsonText)
            if (orderedTitles.isNotEmpty() && orderedTitles.all { it != null }) {
                orderedTitles.forEachIndexed { index, title ->
                    titleMap["s${index + 1}"] = title!!
                }
            }
        }

        if (titleMap.isEmpty()) {
            Timber.w("Falling back to regex parsing for AI rename response")
            val titleObjRegex = """"([^"]+)"\s*:\s*\{[^}]*"cleaned_title"\s*:\s*"([^"]+)"""".toRegex()
            titleObjRegex.findAll(jsonText).forEach { match ->
                val id = match.groupValues[1]
                val title = match.groupValues[2]
                if (title.isNotBlank()) {
                    titleMap[id] = title.trim()
                }
            }
            if (titleMap.isEmpty()) {
                val directTitleRegex = """"([^"]+)"\s*:\s*"([^"]+)"""".toRegex()
                directTitleRegex.findAll(jsonText).forEach { match ->
                    val id = match.groupValues[1]
                    val title = match.groupValues[2]
                    if (title.isNotBlank()) {
                        titleMap[id] = title.trim()
                    }
                }
            }
        }
        return titleMap
    }

    internal fun parseRanksAndTitles(rawResponse: String): Pair<Map<String, Int>, Map<String, String>> {
        val cleaned = AiResponseCleaner.cleanJsonResponse(rawResponse)
        val jsonText = cleaned.jsonPayload()

        val rankMap = mutableMapOf<String, Int>()
        val titleMap = mutableMapOf<String, String>()
        parseJsonEntries(jsonText).forEach { (id, value) ->
            when (value) {
                is JsonObject -> {
                    value.intOrNull("rank", "order", "position", "index")?.let { rankMap[id] = it }
                    val title = value.stringOrNull("cleaned_title")
                        ?: value.stringOrNull("title")
                        ?: value.stringOrNull("name")
                    if (!title.isNullOrBlank()) {
                        titleMap[id] = title.trim()
                    }
                }
                // In case the AI returns direct integer mapping {"id": 1, "id2": 2}
                is JsonPrimitive -> value.intOrNull?.let { rankMap[id] = it }
                else -> Unit
            }
        }

        if (rankMap.isEmpty()) {
            // Some models return an ordered id list (["s2", "s1"]) instead of rank objects.
            val orderedIds = parseJsonStringArray(jsonText)
            if (orderedIds.isNotEmpty() && orderedIds.all { it != null }) {
                orderedIds.forEachIndexed { index, id ->
                    rankMap[id!!] = index + 1
                }
            }
        }

        if (rankMap.isEmpty()) {
            Timber.w("Falling back to regex parsing for AI reorder ranks")
            val rankRegex = """"([^"]+)"\s*:\s*(?:\{\s*"rank"\s*:\s*(\d+)|\s*(\d+))""".toRegex()
            rankRegex.findAll(jsonText).forEach { match ->
                val id = match.groupValues[1]
                val rankStr = match.groupValues[2].ifEmpty { match.groupValues[3] }
                rankStr.toIntOrNull()?.let { rankMap[id] = it }
            }
        }
        if (titleMap.isEmpty()) {
            val titleRegex = """"([^"]+)"\s*:\s*\{[^}]*"cleaned_title"\s*:\s*"([^"]+)"""".toRegex()
            titleRegex.findAll(jsonText).forEach { match ->
                val id = match.groupValues[1]
                val title = match.groupValues[2]
                if (title.isNotBlank()) {
                    titleMap[id] = title.trim()
                }
            }
        }
        return Pair(rankMap, titleMap)
    }

    private data class SyntheticIds(val syntheticToSongId: Map<String, String>)

    private fun buildSyntheticIdMap(songs: List<Song>): SyntheticIds =
        SyntheticIds(songs.mapIndexed { index, song -> "s${index + 1}" to song.id }.toMap())

    /**
     * The AI is given short synthetic ids ("s1", "s2", ...) instead of raw MediaStore/DB ids,
     * because models frequently normalize, renumber, or truncate long numeric ids. Returned
     * keys are mapped back to real song ids here.
     */
    private fun <T> resolveReturnedKeys(
        returned: Map<String, T>,
        syntheticIds: SyntheticIds,
        songs: List<Song>
    ): Map<String, T> {
        if (returned.isEmpty()) return emptyMap()
        val songIdSet = songs.map { it.id }.toSet()
        val resolved = LinkedHashMap<String, T>()
        returned.forEach { (rawKey, value) ->
            resolveReturnedSongId(rawKey, syntheticIds, songIdSet, songs.size)?.let { songId ->
                resolved[songId] = value
            }
        }
        return resolved
    }

    private fun resolveReturnedSongId(
        rawKey: String,
        syntheticIds: SyntheticIds,
        songIdSet: Set<String>,
        maxPosition: Int
    ): String? {
        if (rawKey in songIdSet) return rawKey
        syntheticIds.syntheticToSongId[rawKey]?.let { return it }
        syntheticIds.syntheticToSongId[rawKey.lowercase()]?.let { return it }
        // Some models drop the "s" prefix and echo the 1-based position instead.
        if (rawKey.length <= 12 && rawKey.all { it.isDigit() }) {
            val position = rawKey.toIntOrNull()
            if (position != null && position in 1..maxPosition) {
                return syntheticIds.syntheticToSongId["s$position"]
            }
        }
        return null
    }

    private fun String.jsonPayload(): String =
        if (trimStart().startsWith("[")) {
            AiResponseCleaner.extractJsonArray(this) ?: this
        } else {
            AiResponseCleaner.extractJsonObject(this) ?: this
        }

    /**
     * Parses a top-level JSON string array (`["a", "b"]`), preserving positions.
     * Returns an empty list when the payload is not a string array.
     */
    private fun parseJsonStringArray(jsonText: String): List<String?> {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull()
        val array = root as? JsonArray ?: return emptyList()
        return array.map { element ->
            (element as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    /**
     * Supports both the expected object shape and array responses
     * (`[{"id":"s1","rank":1,...}]`), which some models prefer.
     */
    private fun parseJsonEntries(jsonText: String): List<Pair<String, JsonElement>> {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull() ?: return emptyList()
        return when (root) {
            is JsonArray -> root.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val id = obj.stringOrNull("id")
                    ?: obj.stringOrNull("track_id")
                    ?: obj.stringOrNull("song_id")
                    ?: obj.stringOrNull("key")
                id?.let { it to element }
            }
            is JsonObject -> root.entries.map { it.key to it.value }
            else -> emptyList()
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.intOrNull(vararg keys: String): Int? {
        keys.forEach { key ->
            val primitive = this[key] as? JsonPrimitive ?: return@forEach
            primitive.intOrNull?.let { return it }
            primitive.contentOrNull?.toIntOrNull()?.let { return it }
        }
        return null
    }
}

package com.hideout.app.mobygames

import com.hideout.app.model.GameMetadata
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class MobySearchHit(
    val gameId: Int,
    val title: String,
    val mobyUrl: String?,
)

class MobyGamesClient(
    private val apiKeyProvider: () -> String,
    private val client: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var lastRequestAt = 0L

    suspend fun search(title: String, platformId: Int?): List<MobySearchHit> {
        val key = apiKeyProvider().trim()
        if (key.isBlank()) error("Add a MobyGames API key in Settings.")
        val encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8)
        val encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8)
        val platform = platformId?.let { "&platform=$it" }.orEmpty()
        val url = "https://api.mobygames.com/v2/games?api_key=$encodedKey&title=$encodedTitle&format=brief&limit=10$platform"
        val body = get(url)
        return json.decodeFromString<MobyGamesResponse>(body).games.map {
            MobySearchHit(it.gameId, it.title, it.mobyUrl)
        }
    }

    suspend fun details(gameId: Int): GameMetadata {
        val key = apiKeyProvider().trim()
        if (key.isBlank()) error("Add a MobyGames API key in Settings.")
        val encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8)
        val url = "https://api.mobygames.com/v2/games/$gameId?api_key=$encodedKey"
        val game = json.decodeFromString<MobyGameDetail>(get(url))
        return GameMetadata(
            title = game.title,
            description = game.description,
            genres = game.genres.map { it.genreName },
            coverUrl = game.sampleCover?.image ?: game.sampleCover?.thumbnailImage,
            releaseDate = game.platforms.firstOrNull()?.firstReleaseDate,
            mobyScore = game.mobyScore,
            mobyUrl = game.mobyUrl,
        )
    }

    private suspend fun get(url: String): String = mutex.withLock {
        val wait = 1100 - (System.currentTimeMillis() - lastRequestAt)
        if (wait > 0) delay(wait)
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            lastRequestAt = System.currentTimeMillis()
            if (!response.isSuccessful) error("MobyGames request failed: ${response.code}")
            response.body?.string().orEmpty()
        }
    }
}

@Serializable
private data class MobyGamesResponse(val games: List<MobyBriefGame> = emptyList())

@Serializable
private data class MobyBriefGame(
    @SerialName("game_id") val gameId: Int,
    val title: String,
    @SerialName("moby_url") val mobyUrl: String? = null,
)

@Serializable
private data class MobyGameDetail(
    @SerialName("game_id") val gameId: Int = 0,
    val title: String = "",
    val description: String? = null,
    val genres: List<MobyGenre> = emptyList(),
    @SerialName("sample_cover") val sampleCover: MobyCover? = null,
    val platforms: List<MobyPlatformRelease> = emptyList(),
    @SerialName("moby_score") val mobyScore: Double? = null,
    @SerialName("moby_url") val mobyUrl: String? = null,
)

@Serializable
private data class MobyGenre(@SerialName("genre_name") val genreName: String = "")

@Serializable
private data class MobyCover(
    val image: String? = null,
    @SerialName("thumbnail_image") val thumbnailImage: String? = null,
)

@Serializable
private data class MobyPlatformRelease(
    @SerialName("first_release_date") val firstReleaseDate: String? = null,
)

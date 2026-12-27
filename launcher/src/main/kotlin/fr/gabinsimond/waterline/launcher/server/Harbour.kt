package fr.gabinsimond.waterline.launcher.server

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** `GET /v1/etat`. Un champ absent vaut `null`, jamais zéro : on ne l'affiche pas. */
@Serializable
data class HarbourState(
    val ouvert: Boolean? = null,
    val joueurs: Int? = null,
    val max: Int? = null,
    val maintenance: Boolean = false,
    val annonce: Announcement? = null,
)

@Serializable
data class Announcement(val texte: String)

/** Un événement raconté par le jeu. Le texte s'affiche tel quel, partout pareil. */
@Serializable
data class LogEntry(val texte: String, val quand: Long? = null)

/**
 * Lit la capitainerie, qui relie le jeu, le site, Discord et cette fenêtre.
 *
 * Elle n'est jamais nécessaire pour jouer. Injoignable, lente ou incompréhensible, elle rend
 * `null` et la fenêtre fait sans.
 */
class Harbour(private val base: String) {

    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun state(): HarbourState? = get("/v1/etat", HarbourState.serializer())

    /** Du plus récent au plus ancien. */
    fun log(): List<LogEntry>? = get("/v1/journal", Log.serializer())?.evenements

    private fun <T> get(path: String, type: DeserializationStrategy<T>): T? = try {
        val request = HttpRequest.newBuilder(URI.create(base.trimEnd('/') + path))
            .timeout(TIMEOUT).build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() == 200) json.decodeFromString(type, response.body()) else null
    } catch (e: Exception) {
        null
    }

    @Serializable
    private data class Log(val evenements: List<LogEntry> = emptyList())

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}

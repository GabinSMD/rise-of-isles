package fr.gabinsimond.waterline.launcher.server

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** L'allure d'un joueur. [slim] : le modèle aux bras fins. */
class Skin(val name: String, val png: ByteArray, val slim: Boolean)

/**
 * Le skin des joueurs, demandé à Mojang et gardé dans [dir] : il s'affiche tout de suite au
 * lancement suivant, même sans réseau. Une panne rend `null` et la fenêtre fait sans.
 */
class Skins(
    private val dir: Path,
    private val names: String = "https://api.mojang.com/users/profiles/minecraft/",
    private val profiles: String = "https://sessionserver.mojang.com/session/minecraft/profile/",
) {

    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()
    private val json = Json { ignoreUnknownKeys = true }

    /** Ce qu'on savait la dernière fois. */
    fun remembered(name: String): Skin? = try {
        val card = json.decodeFromString(Card.serializer(), Files.readString(card))
        if (card.name.equals(name, ignoreCase = true)) Skin(card.name, Files.readAllBytes(picture), card.slim) else null
    } catch (e: Exception) {
        null
    }

    fun ask(name: String): Skin? = try {
        if (!name.matches(NAME)) throw IOException("nom impossible")
        val id = text(names + name)["id"]!!.jsonPrimitive.content
        val profile = text(profiles + id)
        val packed = profile["properties"]!!.jsonArray.map { it.jsonObject }
            .first { it["name"]!!.jsonPrimitive.content == "textures" }["value"]!!.jsonPrimitive.content
        val skin = json.parseToJsonElement(String(Base64.getDecoder().decode(packed)))
            .jsonObject["textures"]!!.jsonObject["SKIN"]!!.jsonObject
        val slim = skin["metadata"]?.jsonObject?.get("model")?.jsonPrimitive?.content == "slim"
        // Mojang annonce encore ses images en http.
        val png = bytes(skin["url"]!!.jsonPrimitive.content.replace("http://textures.minecraft.net", "https://textures.minecraft.net"))
        Skin(profile["name"]!!.jsonPrimitive.content, png, slim).also { remember(it) }
    } catch (e: Exception) {
        null
    }

    private fun remember(skin: Skin) = runCatching {
        Files.createDirectories(dir)
        Files.write(picture, skin.png)
        Files.writeString(card, json.encodeToString(Card.serializer(), Card(skin.name, skin.slim)))
    }

    private fun text(url: String) = json.parseToJsonElement(String(bytes(url))).jsonObject

    private fun bytes(url: String): ByteArray {
        val request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
        if (response.statusCode() != 200) throw IOException("$url a répondu ${response.statusCode()}")
        return response.body()
    }

    private val picture get() = dir.resolve("skin.png")
    private val card get() = dir.resolve("skin.json")

    @Serializable
    private data class Card(val name: String, val slim: Boolean)

    companion object {
        private val TIMEOUT: Duration = Duration.ofSeconds(8)
        private val NAME = Regex("[A-Za-z0-9_]{1,16}")
        fun isName(name: String) = NAME.matches(name)
        private val USER = Regex("Setting user: ([A-Za-z0-9_]{1,16})")

        /** Qui a joué ici en dernier, d'après le journal du jeu. */
        fun lastPlayer(gameDir: Path): String? = try {
            Files.newBufferedReader(gameDir.resolve("logs/latest.log"), Charsets.ISO_8859_1).useLines { lines ->
                lines.take(400).firstNotNullOfOrNull { USER.find(it)?.groupValues?.get(1) }
            }
        } catch (e: IOException) {
            null
        }
    }
}

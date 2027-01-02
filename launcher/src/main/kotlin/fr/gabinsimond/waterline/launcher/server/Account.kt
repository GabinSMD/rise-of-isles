package fr.gabinsimond.waterline.launcher.server

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.UUID
import fr.gabinsimond.waterline.launcher.microsoft.Session
import fr.gabinsimond.waterline.launcher.state.Tint
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** `GET /v1/moi`. `capitaine` est vide tant qu'aucun compte Minecraft n'est relié, `couleur` tant qu'aucune n'est choisie. */
@Serializable
data class Member(val nom: String, val capitaine: Captain? = null, val couleur: String? = null)

@Serializable
data class Captain(
    val nom: String, val equipageNom: String? = null, val role: String? = null,
    val contratsHonores: Int? = null, val rang: Rank? = null,
    val renommee: String? = null, val exploits: List<Deed> = emptyList(), val prive: Secret? = null,
)

/** Le rang de la saison. [suivant] est vide pour qui est arrivé en haut. */
@Serializable
data class Rank(val saison: Int, val titre: String, val experience: Int, val suivant: Int? = null)

@Serializable
data class Deed(val titre: String, val nombre: Int)

/** Ce que la capitainerie ne rend qu'au joueur lui-même. Un champ absent ne s'affiche pas. */
@Serializable
data class Secret(
    val minutes: Long? = null, val route: Long? = null, val navires: Int? = null, val perdus: Int? = null,
    val reputation: Repute? = null,
)

@Serializable
data class Repute(val points: Int, val actes: List<Act> = emptyList())

@Serializable
data class Act(val titre: String, val points: Int)

/** Ce qu'il faut pour jouer avec le compte maison. Voir « Le compte maison », dans la spec de la capitainerie. */
sealed interface HousePass {
    /** Le joueur est vérifié : voici sa session de jeu. */
    class Ready(val session: Session) : HousePass

    /** Jamais vérifié : le jeu, ouvert avec le vrai compte Minecraft, montrera ce [secret] une fois. */
    class ToProve(val secret: String) : HousePass
}

/** La capitainerie refuse, et dit pourquoi. Le message se montre tel quel. */
class HouseRefused(message: String) : IOException(message)

/** Pourquoi la connexion n'a pas abouti. Le message se montre tel quel. */
class SignInFailed(message: String) : IOException(message)

/**
 * Le compte Discord du joueur, le même que sur le site.
 *
 * La connexion se fait dans son navigateur : le launcher ne voit jamais son mot de passe. Il n'en
 * garde qu'un jeton à lui, dans [file]. Sans compte, on joue quand même.
 */
class Account(private val harbour: String, private val file: Path) {

    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** Le compte connecté, ou `null`. Une panne de la capitainerie est une [IOException], pas une déconnexion. */
    fun member(): Member? {
        val token = token() ?: return null
        val response = call("GET", "/v1/moi", token)
        if (response.statusCode() == 401) {
            Files.deleteIfExists(file)
            return null
        }
        return response.read(Member.serializer())
    }

    /** La couleur des écrans, pour que le site et le panel la prennent. */
    fun dye(tint: Tint) {
        val token = token() ?: return
        val response = call("POST", "/v1/moi/couleur", token, buildJsonObject { put("couleur", tint.key) }.toString())
        if (response.statusCode() != 200) throw IOException("capitainerie : réponse ${response.statusCode()}")
    }

    /**
     * Un laissez-passer pour relier Minecraft en entrant en jeu, ou `null` : pas connecté, ou déjà relié.
     * Il ne sert qu'une fois, et ne donne pas accès au compte.
     */
    fun pass(): String? {
        val token = token() ?: return null
        val response = call("POST", "/v1/moi/passe", token, "{}")
        return if (response.statusCode() == 401) null else response.read(Pass.serializer()).passe
    }

    /** De quoi jouer avec le compte maison, ou `null` si personne n'est connecté à Discord. */
    fun house(): HousePass? {
        val token = token() ?: return null
        val response = call("POST", "/v1/moi/partie", token, "{}", HOUSE_TIMEOUT)
        when (response.statusCode()) {
            401 -> return null
            403 -> throw HouseRefused(response.trouble())
        }
        val answer = try {
            response.read(House.serializer())
        } catch (e: IOException) {
            // Sans sa cause : elle cite la réponse, donc peut-être le jeton, et le joueur peut copier le détail.
            throw IOException("capitainerie : partie illisible (${response.statusCode()})")
        }
        answer.preuve?.let { return HousePass.ToProve(it) }
        val game = answer.partie ?: throw IOException("capitainerie : ni partie ni preuve")
        return HousePass.Ready(Session(game.nom, UUID.fromString(game.uuid), game.jeton))
    }

    fun signOut() {
        token()?.let { token -> runCatching { call("DELETE", "/v1/moi", token) } }
        Files.deleteIfExists(file)
    }

    /** Une page où finir de relier Minecraft, déjà connectée au même compte. */
    val sitePage: URI get() = URI.create("$base/entrer?pour=site")

    /** Une tentative de connexion. La fermer l'abandonne. */
    inner class SignIn : AutoCloseable {

        private val secret = random()
        // Sur cette machine seulement : personne d'autre ne peut recevoir la réponse.
        private val door = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))

        /** À ouvrir dans le navigateur du joueur. */
        val page: URI = URI.create("$base/entrer?pour=launcher&port=${door.localPort}&defi=${challenge(secret)}")

        /** Attend le retour du navigateur. */
        fun await(patience: Duration = Duration.ofMinutes(5)): Member {
            val end = System.nanoTime() + patience.toNanos()
            while (true) {
                val left = Duration.ofNanos(end - System.nanoTime()).toMillis()
                if (left <= 0) throw SignInFailed(TOO_LATE)
                door.soTimeout = left.toInt()
                val answer = try {
                    listen()
                } catch (e: SocketTimeoutException) {
                    throw SignInFailed(TOO_LATE)
                } catch (e: SocketException) {
                    if (door.isClosed) throw e
                    null // le navigateur ouvre parfois une connexion pour rien
                } ?: continue
                answer["souci"]?.let { throw SignInFailed(TROUBLES[it] ?: LOST) }
                keep(exchange(answer["billet"] ?: continue) ?: continue)
                return member() ?: throw SignInFailed(LOST)
            }
        }

        private fun listen(): Map<String, String>? = door.accept().use { socket ->
            socket.soTimeout = 2_000
            val line = try {
                socket.getInputStream().bufferedReader().readLine()
            } catch (e: SocketTimeoutException) {
                null
            }
            val query = line?.let { Regex("GET /\\?(\\S{1,500}) HTTP/1\\.[01]").matchEntire(it) }?.groupValues?.get(1)
            val answer = try {
                query?.split('&')?.associate {
                    it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), Charsets.UTF_8)
                }
            } catch (e: IllegalArgumentException) {
                null // n'importe quelle page web peut frapper à cette porte
            }
            val body = (if (answer == null) "" else BACK).toByteArray()
            socket.getOutputStream().write(
                ("HTTP/1.1 ${if (answer == null) "404 Not Found" else "200 OK"}\r\nContent-Type: text/html; charset=utf-8\r\n" +
                    "Content-Length: ${body.size}\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray() + body)
            answer
        }

        /** Un billet refusé ne vient pas de notre connexion : `null`, et on attend le bon. */
        private fun exchange(ticket: String): String? {
            val response = call("POST", "/v1/billet", null, buildJsonObject {
                put("billet", ticket)
                put("secret", secret)
            }.toString())
            if (response.statusCode() == 404) return null
            return response.read(Token.serializer()).jeton
        }

        override fun close() = door.close()
    }

    private val base get() = harbour.trimEnd('/')

    private fun call(method: String, path: String, token: String?, body: String? = null, patience: Duration = TIMEOUT): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI.create(base + path)).timeout(patience)
            .method(method, body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
        if (body != null) request.header("Content-Type", "application/json")
        if (token != null) request.header("Authorization", "Bearer $token")
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun <T> HttpResponse<String>.read(type: KSerializer<T>): T {
        if (statusCode() != 200) throw IOException("capitainerie : réponse ${statusCode()}")
        return try {
            json.decodeFromString(type, body())
        } catch (e: SerializationException) {
            throw IOException("capitainerie : réponse incomprise", e)
        }
    }

    private fun HttpResponse<String>.trouble(): String =
        runCatching { json.decodeFromString(Trouble.serializer(), body()).erreur }.getOrNull() ?: "Compte refusé."

    private fun token(): String? = runCatching { Files.readString(file).trim().ifEmpty { null } }.getOrNull()

    private fun keep(token: String) = writePrivately(file, token)

    @Serializable
    private data class Pass(val passe: String? = null)

    @Serializable
    private data class House(val partie: HouseGame? = null, val preuve: String? = null)

    @Serializable
    private data class HouseGame(val jeton: String, val uuid: String, val nom: String)

    @Serializable
    private data class Trouble(val erreur: String)

    @Serializable
    private data class Token(val jeton: String)

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(8)
        /** Elle attend elle-même Mojang, dix secondes au plus. */
        val HOUSE_TIMEOUT: Duration = Duration.ofSeconds(15)
        const val LOST = "La connexion n'a pas abouti. Recommencez."
        const val TOO_LATE = "Connexion trop longue. Recommencez."
        val TROUBLES = mapOf(
            "annule" to "Connexion annulée.",
            "panne" to "Discord ne répond pas.",
            "absent" to "La connexion n'est pas encore ouverte.")
        const val BACK = "<!doctype html><html lang=\"fr\"><meta charset=\"utf-8\"><title>Rise of Isles</title>" +
            "<body style=\"background:#12281c;color:#f6ecd9;font:600 1.5rem system-ui;display:grid;place-items:center;min-height:90vh\">" +
            "<p>Vous pouvez fermer cette page et revenir au launcher.</p>"

        fun random(): String = base64(ByteArray(32).also { SecureRandom().nextBytes(it) })
        fun challenge(secret: String) = base64(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()))
        fun base64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

/** Écrit un secret lisible par le seul joueur, dès sa création. Windows protège déjà son dossier. */
fun writePrivately(file: Path, secret: String) {
    Files.createDirectories(file.parent)
    Files.deleteIfExists(file)
    if ("posix" in file.fileSystem.supportedFileAttributeViews()) {
        Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
    }
    Files.writeString(file, secret)
}

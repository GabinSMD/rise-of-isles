package fr.gabinsimond.waterline.launcher.microsoft

import com.google.gson.JsonParser
import fr.gabinsimond.waterline.launcher.server.writePrivately
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.UUID
import net.lenni0451.commons.gson.elements.GsonObject
import net.lenni0451.commons.httpclient.HttpClient
import net.lenni0451.commons.httpclient.HttpResponse
import net.lenni0451.commons.httpclient.content.impl.URLEncodedFormContent
import net.lenni0451.commons.httpclient.exceptions.HttpRequestException
import net.lenni0451.commons.httpclient.requests.impl.PostRequest
import net.raphimc.minecraftauth.MinecraftAuth
import net.raphimc.minecraftauth.java.JavaAuthManager
import net.raphimc.minecraftauth.java.exception.MinecraftProfileNotFoundException
import net.raphimc.minecraftauth.java.model.MinecraftProfile
import net.raphimc.minecraftauth.msa.data.MsaConstants
import net.raphimc.minecraftauth.msa.data.MsaEnvironment
import net.raphimc.minecraftauth.msa.exception.MsaRequestException
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig
import net.raphimc.minecraftauth.msa.model.MsaToken
import net.raphimc.minecraftauth.msa.responsehandler.MsaResponseHandler
import net.raphimc.minecraftauth.xbl.exception.XblRequestException

/** De quoi entrer en jeu. [token] vaut le compte pendant une journée : jamais dans un journal. */
class Session(val name: String, val id: UUID, val token: String)

/** Pourquoi la session ne s'ouvre pas, et quoi faire. */
class SignInRefused(val title: String, val remedy: String, cause: Throwable? = null) : IOException(title, cause)

/**
 * Le compte Microsoft du joueur, celui qui possède Minecraft.
 *
 * On se connecte dans son navigateur : le launcher ne voit jamais le mot de passe. Ce qu'il en
 * garde est dans [file], lisible par le seul joueur. La suite, de Microsoft à Minecraft, est
 * l'affaire de MinecraftAuth.
 *
 * @param clientId notre application, enregistrée chez Microsoft et admise par Mojang
 */
class MicrosoftAccount internal constructor(
    private val clientId: String,
    private val file: Path,
    private val http: HttpClient,
) {

    constructor(clientId: String, file: Path) :
        this(clientId, file, MinecraftAuth.createHttpClient("RiseOfIslesLauncher"))

    /** Le nom du dernier joueur connecté, sans rien demander à personne. */
    val lastName: String?
        get() = runCatching { read()?.minecraftProfile?.cached?.name }.getOrNull()

    /**
     * Rouvre la session sans déranger le joueur, ou `null` s'il doit se connecter. Une panne de
     * réseau est une [IOException], pas une déconnexion.
     */
    @Synchronized
    fun session(): Session? {
        val account = read() ?: return null
        return try {
            open(account)
        } catch (e: MsaRequestException) {
            // Seul Microsoft, en clair, peut dire que l'accord ne vaut plus rien.
            if (e.error != "invalid_grant" && e.error != "interaction_required") throw e
            signOut()
            null
        }
    }

    @Synchronized
    fun signOut() {
        Files.deleteIfExists(file)
    }

    private fun read(): JavaAuthManager? {
        if (!Files.isRegularFile(file)) return null
        return try {
            JavaAuthManager.fromJson(http, JsonParser.parseString(Files.readString(file)).asJsonObject)
                .takeIf { it.msaApplicationConfig.clientId == clientId }
        } catch (e: RuntimeException) {
            null // abîmé : on se reconnecte
        }
    }

    private fun open(account: JavaAuthManager): Session {
        try {
            // Le jeton vaut une journée et ressert jusqu'au bout : Mojang limite vite les demandes.
            val token = account.minecraftToken.upToDate
            val profile = profile(account)
            return Session(profile.name, profile.id, token.token)
        } catch (e: IOException) {
            throw explain(e)
        } finally {
            writePrivately(file, JavaAuthManager.toJson(account).toString())
        }
    }

    /**
     * Relu chaque fois : le joueur a pu changer de nom, ou ne plus avoir le jeu. Mais si Mojang est
     * débordé, ce qu'on sait déjà suffit : le serveur vérifiera de toute façon.
     */
    private fun profile(account: JavaAuthManager): MinecraftProfile {
        val known = if (account.minecraftProfile.hasValue()) account.minecraftProfile.cached else null
        return try {
            account.minecraftProfile.refresh()
        } catch (e: HttpRequestException) {
            if (known == null || e is MinecraftProfileNotFoundException) throw e
            known
        }
    }

    /** Une tentative de connexion. La fermer l'abandonne. */
    inner class SignIn : AutoCloseable {

        private val secret = random()
        private val state = random()
        // Sur cette machine seulement : personne d'autre ne peut recevoir la réponse.
        private val door = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        private val back = "http://localhost:${door.localPort}"

        /** À ouvrir dans le navigateur du joueur. */
        val page: URI = URI.create(
            ENVIRONMENT.authorizeUrl + "?" + mapOf(
                "client_id" to clientId, "response_type" to "code", "response_mode" to "query",
                "redirect_uri" to back, "scope" to SCOPE, "state" to state, "prompt" to "select_account",
                "code_challenge" to challenge(secret), "code_challenge_method" to "S256",
            ).entries.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, Charsets.UTF_8)}" })

        /** Attend le retour du navigateur. */
        fun await(patience: Duration = Duration.ofMinutes(5)): Session {
            val end = System.nanoTime() + patience.toNanos()
            while (true) {
                val left = Duration.ofNanos(end - System.nanoTime()).toMillis()
                if (left <= 0) throw tooLate()
                door.soTimeout = left.toInt()
                val answer = try {
                    listen()
                } catch (e: SocketTimeoutException) {
                    throw tooLate()
                } catch (e: SocketException) {
                    if (door.isClosed) throw e
                    null // le navigateur ouvre parfois une connexion pour rien
                } ?: continue
                if (answer["error"] == "access_denied") throw SignInRefused("Connexion annulée", "Cliquez à nouveau pour recommencer.")
                answer["error"]?.let { throw SignInRefused(LOST, "Recommencez.", IOException("$it : ${answer["error_description"]}")) }
                return enter(answer["code"] ?: continue)
            }
        }

        private fun enter(code: String): Session {
            val token = try {
                http.executeAndHandle(CodeRequest(code, back, secret))
            } catch (e: IOException) {
                throw explain(e)
            }
            val account = JavaAuthManager.create(http)
                .msaApplicationConfig(MsaApplicationConfig(clientId, SCOPE, null, null, ENVIRONMENT))
                .login(token)
            return synchronized(this@MicrosoftAccount) { open(account) }
        }

        private fun listen(): Map<String, String>? = door.accept().use { socket ->
            socket.soTimeout = 2_000
            val line = try {
                socket.getInputStream().bufferedReader().readLine()
            } catch (e: SocketTimeoutException) {
                null
            }
            val query = line?.let { Regex("GET /\\?(\\S{1,8000}) HTTP/1\\.[01]").matchEntire(it) }?.groupValues?.get(1)
            val answer = try {
                query?.split('&')?.associate {
                    it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), Charsets.UTF_8)
                }
            } catch (e: IllegalArgumentException) {
                null
            }?.takeIf { it["state"] == state } // n'importe quelle page web peut frapper à cette porte
            val body = (if (answer == null) "" else BACK).toByteArray()
            socket.getOutputStream().write(
                ("HTTP/1.1 ${if (answer == null) "404 Not Found" else "200 OK"}\r\nContent-Type: text/html; charset=utf-8\r\n" +
                    "Content-Length: ${body.size}\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray() + body)
            answer
        }

        override fun close() = door.close()
    }

    /** Échange le code reçu du navigateur. MinecraftAuth ne sait pas y joindre la preuve PKCE. */
    private inner class CodeRequest(code: String, back: String, secret: String) :
        PostRequest(ENVIRONMENT.tokenUrl), MsaResponseHandler<MsaToken> {

        init {
            setContent(URLEncodedFormContent(mapOf(
                "client_id" to clientId, "scope" to SCOPE, "grant_type" to "authorization_code",
                "code" to code, "redirect_uri" to back, "code_verifier" to secret)))
        }

        override fun handle(response: HttpResponse, json: GsonObject) = MsaToken(
            System.currentTimeMillis() + json.reqInt("expires_in") * 1000L,
            json.reqString("access_token"), json.getString("refresh_token", null))
    }

    private companion object {
        val ENVIRONMENT = MsaEnvironment.MICROSOFT_ONLINE_CONSUMERS
        const val SCOPE = MsaConstants.SCOPE_OFFLINE_ACCESS
        const val LOST = "La connexion n'a pas abouti"

        fun tooLate() = SignInRefused("Connexion trop longue", "Recommencez.")

        /** Les refus que le joueur peut comprendre. Le reste remonte tel quel. */
        fun explain(e: IOException): IOException = when (e) {
            is MinecraftProfileNotFoundException ->
                SignInRefused("Ce compte n'a pas Minecraft", "Il faut Minecraft : Java Edition, sur ce compte Microsoft.", e)
            is XblRequestException -> when (e.errorCode) {
                XblRequestException.XO_E_ACCOUNT_CREATION_REQUIRED ->
                    SignInRefused("Pas encore de profil Xbox", "Crée-le sur xbox.com, c'est gratuit.", e)
                XblRequestException.XO_E_ACCOUNT_TERMS_OF_USE_NOT_ACCEPTED ->
                    SignInRefused("Conditions Xbox à accepter", "Connectez-vous une fois sur xbox.com.", e)
                XblRequestException.XO_E_ACCOUNT_CHILD_NOT_IN_FAMILY,
                XblRequestException.XO_E_ACCOUNT_PARENTALLY_RESTRICTED,
                XblRequestException.XO_E_ACCOUNT_AGE_VERIFICATION_REQUIRED ->
                    SignInRefused("Compte enfant", "Un parent doit l'autoriser sur account.microsoft.com/family.", e)
                XblRequestException.XO_E_ACCOUNT_COUNTRY_NOT_AUTHORIZED ->
                    SignInRefused("Xbox Live absent de votre pays", "Microsoft n'ouvre pas ce compte.", e)
                XblRequestException.XO_E_ENFORCEMENT_BAN ->
                    SignInRefused("Compte suspendu par Xbox", "Vois avec le support Xbox.", e)
                else -> SignInRefused(LOST, "Xbox Live a refusé. Copiez le détail et envoyez-le.", e)
            }
            is MsaRequestException -> e
            is HttpRequestException -> if (e.response.statusCode == 429) {
                SignInRefused("Mojang est débordé", "Attendez cinq minutes, puis réessayez. Vous restez connecté.", e)
            } else SignInRefused(LOST, "Minecraft a refusé. Copiez le détail et envoyez-le.", e)
            else -> e
        }

        const val BACK = "<!doctype html><html lang=\"fr\"><meta charset=\"utf-8\"><title>Rise of Isles</title>" +
            "<body style=\"background:#0b1a14;color:#f6ecd9;font:600 1.5rem system-ui;display:grid;place-items:center;min-height:90vh\">" +
            "<p>C'est bon, le jeu se prépare. Vous pouvez fermer cette page.</p>"

        fun random(): String = base64(ByteArray(32).also { SecureRandom().nextBytes(it) })
        fun challenge(secret: String) = base64(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()))
        fun base64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

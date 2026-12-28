package fr.gabinsimond.waterline.launcher.microsoft

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.time.Duration
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import net.lenni0451.commons.httpclient.HttpClient
import net.lenni0451.commons.httpclient.HttpResponse
import net.lenni0451.commons.httpclient.retry.RetryConfig
import net.lenni0451.commons.httpclient.executor.RequestExecutor
import net.lenni0451.commons.httpclient.requests.HttpContentRequest
import net.lenni0451.commons.httpclient.requests.HttpRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Microsoft, Xbox Live et Minecraft de poche : aucune requête ne sort de la machine. */
class MicrosoftAccountTest {

    @TempDir lateinit var dir: Path
    private val file get() = dir.resolve("compte-minecraft")

    /** Ce que répond chaque adresse, à la place de la réponse normale. */
    private val instead = mutableMapOf<String, Pair<Int, String>>()
    private val asked = mutableListOf<String>()
    private var form = emptyMap<String, String>()
    private var cut = false

    private val http = HttpClient { client ->
        object : RequestExecutor(client) {
            override fun execute(request: HttpRequest): HttpResponse {
                if (cut) throw IOException("réseau coupé")
                val url = request.url.toString()
                asked += url
                if (url.endsWith("/token")) form = params((request as HttpContentRequest).content!!.asString)
                val (code, body) = instead.entries.find { it.key in url }?.value ?: (200 to normal(url))
                return HttpResponse(request.url, code, body.toByteArray(), mapOf("Content-Type" to listOf("application/json")))
            }
        }
    }.setRetryHandler(RetryConfig(0, 0))

    private fun normal(url: String) = when {
        url.endsWith("/token") -> """{"expires_in":3600,"access_token":"ms","refresh_token":"encore"}"""
        "launcher/login" in url -> """{"expires_in":86400,"token_type":"Bearer","access_token":"jeton-minecraft"}"""
        "minecraft/profile" in url -> """{"id":"853c80ef3c3749fdaa49938b674adae6","name":"Morvan"}"""
        else -> """{"IssueInstant":"2026-01-01T00:00:00Z","NotAfter":"2099-01-01T00:00:00Z","Token":"x",
            "DisplayClaims":{"xui":[{"uhs":"u"}],"xdi":{"did":"d"}}}"""
    }

    private fun account(id: String = ID) = MicrosoftAccount(id, file, http)

    private fun params(query: String) = query.split('&').associate {
        it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8)
    }

    private fun knock(url: String): Int =
        (URI(url.replace("localhost", "127.0.0.1")).toURL().openConnection() as HttpURLConnection).responseCode

    /** Joue le navigateur. [answer] reçoit l'état attendu et rend ce que Microsoft renverrait. */
    private fun signIn(answer: (String) -> String): Session {
        account().SignIn().use { attempt ->
            val page = params(attempt.page.rawQuery)
            val waiting = CompletableFuture.supplyAsync { attempt.await(Duration.ofSeconds(10)) }
            knock(page["redirect_uri"] + "/?" + answer(page["state"]!!))
            try {
                val session = waiting.get(10, TimeUnit.SECONDS)
                val proof = MessageDigest.getInstance("SHA-256").digest(form["code_verifier"]!!.toByteArray())
                assertEquals(page["code_challenge"], Base64.getUrlEncoder().withoutPadding().encodeToString(proof))
                assertEquals(page["redirect_uri"], form["redirect_uri"])
                return session
            } catch (e: java.util.concurrent.ExecutionException) {
                throw e.cause!!
            }
        }
    }

    private fun enter() = signIn { "code=bon&state=$it" }

    @Test
    fun `signing in once is enough`() {
        val session = enter()
        assertEquals("Morvan", session.name)
        assertEquals("jeton-minecraft", session.token)
        assertEquals("853c80ef-3c37-49fd-aa49-938b674adae6", session.id.toString())
        if ("posix" in file.fileSystem.supportedFileAttributeViews()) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
        }

        asked.clear()
        val again = account()
        assertEquals("Morvan", again.lastName)
        assertTrue(asked.isEmpty(), "le nom se lit sans réseau")
        assertEquals("Morvan", again.session()!!.name)
        assertEquals(1, asked.size, "le jeton du jour ressert, seul le profil est relu : $asked")
    }

    @Test
    fun `an answer to someone else's request is ignored`() {
        account().SignIn().use { attempt ->
            val page = params(attempt.page.rawQuery)
            val waiting = CompletableFuture.supplyAsync { attempt.await(Duration.ofSeconds(10)) }
            assertEquals(404, knock(page["redirect_uri"] + "/?code=volé&state=autre"))
            assertFalse(waiting.isDone)
            assertEquals(200, knock(page["redirect_uri"] + "/?code=bon&state=" + page["state"]))
            assertEquals("Morvan", waiting.get(10, TimeUnit.SECONDS).name)
        }
    }

    @Test
    fun `each refusal says what to do`() {
        fun refusal() = assertThrows(SignInRefused::class.java) { enter() }.title
        instead["minecraft/profile"] = 404 to """{"error":"NOT_FOUND","errorMessage":"absent"}"""
        assertEquals("Ce compte n'a pas Minecraft", refusal())
        instead.clear()
        instead["xsts.auth"] = 401 to """{"XErr":2148916233}"""
        assertEquals("Pas encore de profil Xbox", refusal())
        instead["xsts.auth"] = 401 to """{"XErr":2148916238}"""
        assertEquals("Compte enfant", refusal())
        instead.clear()
        instead["launcher/login"] = 403 to """{"error":"FORBIDDEN","errorMessage":"Invalid app registration"}"""
        assertEquals("La connexion n'a pas abouti", refusal())
        assertEquals("Connexion annulée",
            assertThrows(SignInRefused::class.java) { signIn { "error=access_denied&state=$it" } }.title)
    }

    @Test
    fun `a lost network does not sign anyone out, a withdrawn consent does`() {
        enter()
        cut = true
        assertThrows(IOException::class.java) { account().session() }
        cut = false
        assertNotNull(account().session())

        // Tout a expiré, et Microsoft ne veut plus renouveler.
        Files.writeString(file, Files.readString(file).replace(Regex("\"expireTimeMs\":\\d+"), "\"expireTimeMs\":1"))
        instead["/token"] = 400 to """{"error":"invalid_grant","error_description":"retiré"}"""
        assertNull(account().session())
        assertFalse(Files.exists(file))
    }

    @Test
    fun `an overloaded mojang is waited for, not insisted upon`() {
        enter()
        val busy = 429 to """{"path":"/launcher/login"}"""
        instead["api.minecraftservices.com"] = busy
        assertEquals("Morvan", account().session()!!.name, "le jeton du jour vaut encore")

        Files.writeString(file, Files.readString(file).replace(Regex("\"expireTimeMs\":\\d+"), "\"expireTimeMs\":1"))
        asked.clear()
        assertEquals("Mojang est débordé", assertThrows(SignInRefused::class.java) { account().session() }.title)
        assertEquals(1, asked.count { "launcher/login" in it })
        assertTrue(Files.exists(file), "le joueur reste connecté")
    }

    @Test
    fun `another application or a damaged file asks to sign in again`() {
        enter()
        assertNull(account("11111111-2222-3333-4444-555555555555").session())
        Files.writeString(file, "{")
        assertNull(account().session())
        assertNull(account().lastName)
    }

    private companion object {
        const val ID = "00000000-1111-2222-3333-444444444444"
    }
}

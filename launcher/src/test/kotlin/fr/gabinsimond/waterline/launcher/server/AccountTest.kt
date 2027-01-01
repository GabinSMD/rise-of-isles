package fr.gabinsimond.waterline.launcher.server

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.time.Duration
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class AccountTest {

    @TempDir lateinit var dir: Path
    private val file get() = dir.resolve("jeu/compte")
    private var challenge = ""
    private var broken = false
    private var garbled = false
    private var house = 200 to "{}"
    private val sessions = mutableSetOf<String>()

    /** Une capitainerie de poche : un seul bon billet, pour qui connaît le secret du défi. */
    private val harbour = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/v1/") { ex ->
            val token = ex.requestHeaders.getFirst("Authorization")?.removePrefix("Bearer ")
            val asked = "${ex.requestMethod} ${ex.requestURI}"
            val (code, body) = when {
                broken -> 503 to "{}"
                garbled -> 200 to "<html>"
                asked == "POST /v1/billet" -> {
                    val sent = Json.parseToJsonElement(ex.requestBody.reader().readText()).jsonObject
                    val secret = sent["secret"]!!.jsonPrimitive.content
                    val same = Base64.getUrlEncoder().withoutPadding().encodeToString(
                        MessageDigest.getInstance("SHA-256").digest(secret.toByteArray())) == challenge
                    if (same && sent["billet"]!!.jsonPrimitive.content == "bon") {
                        sessions += "jeton"
                        200 to """{"jeton":"jeton"}"""
                    } else {
                        404 to "{}"
                    }
                }
                token !in sessions -> 401 to "{}"
                asked == "DELETE /v1/moi" -> { sessions.clear(); 200 to "{}" }
                asked == "POST /v1/moi/partie" -> house
                else -> 200 to """{"nom":"Anne","capitaine":{"nom":"Morvan","contratsHonores":3,"rang":{"saison":2,"titre":"Légende","experience":3300,"suivant":null,"passees":[]},"exploits":[{"id":"navire","titre":"Navire coulé","nombre":1}],"prive":{"minutes":10,"reputation":{"points":-3,"actes":[{"titre":"Recel","points":-3,"quand":1}]}}}}"""
            }
            ex.sendResponseHeaders(code, body.toByteArray().size.toLong())
            ex.responseBody.use { it.write(body.toByteArray()) }
        }
        start()
    }
    private val account get() = Account("http://127.0.0.1:${harbour.address.port}/", file)

    @AfterEach fun stop() = harbour.stop(0)

    private fun Account.SignIn.query() =
        page.query.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }

    private fun visit(port: String, path: String): Int =
        (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).responseCode

    @Test
    fun `signs in once the browser comes back, ignoring everything else`() {
        account.SignIn().use { attempt ->
            val query = attempt.query()
            assertEquals("launcher", query["pour"])
            challenge = query.getValue("defi")
            val port = query.getValue("port")
            val waiting = CompletableFuture.supplyAsync { attempt.await() }
            Socket("127.0.0.1", port.toInt()).close() // le navigateur prépare parfois une connexion pour rien
            assertEquals(404, visit(port, "/favicon.ico"))
            assertEquals(200, visit(port, "/?billet=faux"))
            assertEquals(404, visit(port, "/?billet=%zz"))
            assertFalse(waiting.isDone)
            assertEquals(200, visit(port, "/?billet=bon"))
            val morvan = Captain(
                "Morvan", contratsHonores = 3, rang = Rank(2, "Légende", 3300), exploits = listOf(Deed("Navire coulé", 1)),
                prive = Secret(minutes = 10, reputation = Repute(-3, listOf(Act("Recel", -3)))))
            assertEquals(Member("Anne", morvan), waiting.get(5, TimeUnit.SECONDS))
        }
        assertEquals("Anne", account.member()?.nom, "gardé au prochain lancement")
        if ("posix" in file.fileSystem.supportedFileAttributeViews()) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
        }
        account.signOut()
        assertTrue(sessions.isEmpty())
        assertNull(account.member())
    }

    @Test
    fun `says why it failed`() {
        account.SignIn().use { attempt ->
            val waiting = CompletableFuture.supplyAsync { runCatching { attempt.await() }.exceptionOrNull() }
            visit(attempt.query().getValue("port"), "/?souci=annule")
            assertEquals("Connexion annulée.", waiting.get(5, TimeUnit.SECONDS)?.message)
        }
        account.SignIn().use { attempt ->
            assertThrows(SignInFailed::class.java) { attempt.await(Duration.ofMillis(50)) }
        }
    }

    @Test
    fun `the house gives a session, asks for a proof, or says no`() {
        assertNull(account.house(), "sans Discord, pas de compte maison")
        Files.createDirectories(file.parent)
        Files.writeString(file, "jeton")
        sessions += "jeton"
        house = 200 to """{"partie":{"jeton":"secret","uuid":"11111111-1111-4111-8111-111111111111","nom":"Morvan"}}"""
        val session = (account.house() as HousePass.Ready).session
        assertEquals(listOf("Morvan", "11111111-1111-4111-8111-111111111111", "secret"),
            listOf(session.name, session.id.toString(), session.token))
        house = 200 to """{"preuve":"abc"}"""
        assertEquals("abc", (account.house() as HousePass.ToProve).secret)
        house = 403 to """{"erreur":"Mojang ne connaît plus ce compte Minecraft."}"""
        assertEquals("Mojang ne connaît plus ce compte Minecraft.",
            assertThrows(HouseRefused::class.java) { account.house() }.message)
        house = 200 to "{}"
        assertThrows(IOException::class.java) { account.house() }
        broken = true
        assertThrows(IOException::class.java) { account.house() }
        assertTrue(Files.exists(file), "une panne ne déconnecte personne")
    }

    @Test
    fun `a harbour in trouble does not sign anyone out`() {
        Files.createDirectories(file.parent)
        Files.writeString(file, "jeton")
        broken = true
        assertThrows(IOException::class.java) { account.member() }
        assertTrue(Files.exists(file))
        broken = false
        garbled = true
        assertThrows(IOException::class.java) { account.member() }
        garbled = false
        assertNull(account.member())
        assertFalse(Files.exists(file), "session finie : le jeton ne sert plus")
    }
}

package fr.gabinsimond.waterline.launcher.ui

import com.sun.net.httpserver.HttpServer
import fr.gabinsimond.waterline.launcher.install.PackInstaller
import fr.gabinsimond.waterline.launcher.install.PackRefused
import fr.gabinsimond.waterline.launcher.manifest.JavaInfo
import fr.gabinsimond.waterline.launcher.manifest.Links
import fr.gabinsimond.waterline.launcher.manifest.MinecraftInfo
import fr.gabinsimond.waterline.launcher.manifest.ModEntry
import fr.gabinsimond.waterline.launcher.manifest.PackInfo
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.manifest.ServerInfo
import fr.gabinsimond.waterline.launcher.microsoft.Session
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.official.OfficialLauncher
import fr.gabinsimond.waterline.launcher.state.Graphics
import fr.gabinsimond.waterline.launcher.state.Settings
import fr.gabinsimond.waterline.launcher.server.Isle
import fr.gabinsimond.waterline.launcher.state.Tint
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LauncherModelTest {

    private class FakeForge(var fails: Boolean = false) : Forge {
        var installs = 0
        override fun isInstalled(manifest: PackManifest) = installs > 0
        override fun install(manifest: PackManifest) {
            installs++ // comme le vrai : son profil est là même quand la suite échoue
            if (fails) throw DownloadException("processeur en échec")
        }
    }

    private fun pack(version: Int = 1) = PackManifest(
        1, PackInfo(version, ""), "0.1.0", MinecraftInfo("1.20.1", "47.4.2"),
        ServerInfo("127.0.0.1", 1, "banc"), JavaInfo(17), emptyList())

    private val forge = FakeForge()
    private var read: () -> PackManifest = { pack() }
    private val opened = LinkedBlockingQueue<URI>()

    /** Un jeu de poche : `sh` à la place de Minecraft. */
    private class FakeDirect(var known: Boolean, var script: String = "exit 0") : DirectPlay {
        var installs = 0
        var cut = false
        var gaveUp = CountDownLatch(1)
        override val lastName get() = if (known) "Morvan" else null
        private val session = Session("Morvan", UUID(1, 2), "secret")
        override fun session() = session.takeIf { known }
        override fun signIn(browse: (URI) -> Unit): Session? {
            browse(URI("https://microsoft.example"))
            return if (gaveUp.await(200, TimeUnit.MILLISECONDS)) null else session.also { known = true }
        }
        override fun giveUp() = gaveUp.countDown()
        override fun signOut() { known = false }
        override fun install(manifest: PackManifest, onStep: (String, Int, Int) -> Unit) {
            installs++
            if (cut) throw DownloadException("coupé")
        }
        /** Qui a joué, chez qui, et si l'on allait droit au serveur. */
        val games = mutableListOf<Triple<String, String?, Boolean>>()
        override fun start(manifest: PackManifest, session: Session, settings: Settings, house: String?): Process {
            games += Triple(session.name, house, settings.joinServer)
            return ProcessBuilder("sh", "-c", script).start()
        }
        override fun lastWords() = "jeton secret"
    }

    private fun model(
        scope: CoroutineScope, dir: Path, withMinecraft: Boolean = true, direct: DirectPlay? = null, engine: Engine? = direct,
        machine: Int = 8, suited: Graphics = Graphics.EQUILIBRE,
    ): LauncherModel {
        val minecraft = Files.createDirectories(dir.resolve("minecraft"))
        if (withMinecraft) Files.writeString(minecraft.resolve("launcher_profiles.json"), """{"profiles":{}}""")
        val game = Files.createDirectories(dir.resolve("jeu"))
        return LauncherModel(
            scope, game, { read() }, PackInstaller(game, Downloader()), forge,
            OfficialLauncher(minecraft, listOf(listOf("true"))), "icone", direct, machineMemory = machine, engine = engine, suited = suited) { opened += it }
    }

    private suspend fun CoroutineScope.settle() = coroutineContext.job.children.toList().joinAll()

    private fun Game.problem() = (this as Game.Blocked).problem.title

    @Test
    fun `one press installs everything then hands over`(@TempDir dir: Path) = runBlocking {
        val model = model(this, dir)
        model.check(); settle()
        assertEquals(Game.NotInstalled, model.game)
        model.act(); settle()
        assertEquals(Game.HandedOver, model.game)
        assertEquals(1, forge.installs)
        assertTrue(Files.readString(dir.resolve("minecraft/launcher_profiles.json")).contains("1.20.1-forge-47.4.2"))
        assertTrue(Files.exists(dir.resolve("jeu/servers.dat")))

        model.check(); settle()
        assertEquals(Game.UpToDate, model.game)
        model.act(); settle()
        assertEquals(1, forge.installs, "rien à refaire la deuxième fois")
    }

    @Test
    fun `a forge that stopped halfway is installed again`(@TempDir dir: Path) = runBlocking {
        forge.fails = true
        val model = model(this, dir)
        model.act(); settle()
        model.check(); settle()
        model.act(); settle()
        assertEquals("Forge n'a pas pu s'installer", model.game.problem())

        forge.fails = false
        model.act(); settle()
        assertEquals(Game.HandedOver, model.game)
        assertEquals(2, forge.installs)
    }

    @Test
    fun `an unreachable server is said, then retried`(@TempDir dir: Path) = runBlocking {
        read = { throw DownloadException("coupé") }
        val model = model(this, dir)
        model.check(); settle()
        assertEquals("Serveur injoignable", model.game.problem())
        read = { pack() }
        model.act(); settle()
        assertEquals(Game.NotInstalled, model.game, "réessayer vérifie, sans rien installer")
    }

    @Test
    fun `a server lost since the start does not keep anyone ashore`(@TempDir dir: Path) = runBlocking {
        val model = model(this, dir)
        model.check(); settle()
        read = { throw DownloadException("coupé") }
        model.act(); settle()
        assertEquals(Game.HandedOver, model.game)
    }

    @Test
    fun `a forged pack is never installed, even over a good one`(@TempDir dir: Path) = runBlocking {
        val model = model(this, dir)
        model.check(); settle()
        read = { throw PackRefused.NotAuthentic() }
        model.act(); settle()
        assertEquals("Pack refusé", model.game.problem())
        assertEquals(0, forge.installs)
    }

    @Test
    fun `without minecraft it says so before downloading anything`(@TempDir dir: Path) = runBlocking {
        val model = model(this, dir, withMinecraft = false)
        model.check(); settle()
        model.act(); settle()
        assertEquals("Minecraft introuvable", model.game.problem())
        assertFalse(Files.exists(dir.resolve("jeu/mods")))
    }

    @Test
    fun `a silent server is closed, not empty`(@TempDir dir: Path) = runBlocking {
        val model = model(this, dir)
        model.check(); settle()
        model.lookAtSea()
        assertEquals(Sea(open = false), model.sea)
    }

    @Test
    fun `asks the server itself when the harbour believes it closed`(@TempDir dir: Path) = runBlocking {
        val harbour = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        harbour.createContext("/v1/etat") { ex ->
            val body = """{"ouvert":false,"joueurs":0,"vuLe":null}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        harbour.start()
        val json = """{"players":{"max":20,"online":3}}""".toByteArray()
        val minecraft = ServerSocket(0)
        thread(isDaemon = true) {
            minecraft.accept().use { socket ->
                repeat(2) { socket.getInputStream().let { it.readNBytes(it.read()) } }
                socket.getOutputStream().write(
                    byteArrayOf((json.size + 2).toByte(), 0, json.size.toByte()) + json)
            }
        }
        read = {
            pack().copy(
                server = ServerInfo("127.0.0.1", minecraft.localPort, "banc"),
                links = Links("http://127.0.0.1:${harbour.address.port}"))
        }
        try {
            val model = model(this, dir)
            model.check(); settle()
            model.lookAtSea()
            assertEquals(Sea(open = true, players = 3), model.sea)
        } finally {
            harbour.stop(0)
            minecraft.close()
        }
    }

    @Test
    fun `reads the isles and the next meeting from the harbour`(@TempDir dir: Path) = runBlocking {
        val soon = System.currentTimeMillis() + 3_600_000
        val harbour = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        harbour.createContext("/") { ex ->
            val body = when (ex.requestURI.path) {
                "/v1/etat" -> """{"ouvert":true,"joueurs":2}"""
                "/v1/iles" -> """{"iles":[{"id":"a","nom":"Marétos","equipage":null,"x":1158,"z":38,"conteste":false}]}"""
                "/v1/journal" -> """{"evenements":[{"texte":"Loin","rendezvous":${soon + 9}},{"texte":"Bientôt","rendezvous":$soon},{"texte":"Passé","rendezvous":5}]}"""
                else -> "{}"
            }.toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        harbour.start()
        read = { pack().copy(links = Links("http://127.0.0.1:${harbour.address.port}")) }
        try {
            val model = model(this, dir)
            model.check(); settle()
            model.lookAtSea()
            assertEquals(listOf(Isle("Marétos", 1158.0, 38.0)), model.sea.isles)
            assertEquals("Bientôt", model.sea.meeting?.texte)
        } finally {
            harbour.stop(0)
        }
    }

    @Test
    fun `signs in through the browser, a second click replacing the first`(@TempDir dir: Path) = runBlocking {
        var pass: String? = "abc"
        val harbour = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        harbour.createContext("/") { ex ->
            val body = when (ex.requestURI.path) {
                "/v1/billet" -> """{"jeton":"j"}"""
                "/v1/moi" -> """{"nom":"Anne","capitaine":null}"""
                "/v1/moi/passe" -> """{"passe":${pass?.let { "\"$it\"" }}}"""
                else -> "{}"
            }.toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        harbour.start()
        read = { pack().copy(links = Links("http://127.0.0.1:${harbour.address.port}")) }
        try {
            val model = model(this, dir)
            model.check(); settle()
            model.lookAtAccount()
            assertEquals(Identity.Out(), model.identity)
            model.signIn()
            model.signIn()
            val ports = List(2) { withContext(Dispatchers.IO) { opened.take() } }.map { Regex("port=(\\d+)").find(it.query)!!.groupValues[1] }
            // Une seule des deux portes reste ouverte : la dernière.
            withContext(Dispatchers.IO) {
                ports.forEach { runCatching { URI("http://127.0.0.1:$it/?billet=b").toURL().readText() } }
            }
            settle()
            assertEquals("Anne", (model.identity as Identity.In).member.nom)
            val left = dir.resolve("jeu/waterline-passe")
            model.act(); settle()
            assertEquals(listOf("127.0.0.1:1", "abc"), Files.readAllLines(left))
            pass = null // relié entre-temps : l'ancien ne doit pas rester
            model.act(); settle()
            assertEquals(Game.HandedOver, model.game)
            assertFalse(Files.exists(left))
            model.signOut(); settle()
            assertEquals(Identity.Out(), model.identity)
            assertFalse(Files.exists(dir.resolve("jeu/compte")))
        } finally {
            harbour.stop(0)
        }
    }

    @Test
    fun `the last colour chosen wins, here or on the panel`(@TempDir dir: Path) = runBlocking {
        var kept: String? = null
        val harbour = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        harbour.createContext("/") { ex ->
            if (ex.requestURI.path == "/v1/moi/couleur") {
                kept = Regex("\"couleur\":\"(\\w+)\"").find(ex.requestBody.reader().readText())!!.groupValues[1]
            }
            val body = """{"nom":"Anne","couleur":${kept?.let { "\"$it\"" }}}""".toByteArray()
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        harbour.start()
        read = { pack().copy(links = Links("http://127.0.0.1:${harbour.address.port}")) }
        try {
            val model = model(this, dir)
            val game = dir.resolve("jeu")
            Files.writeString(game.resolve("compte"), "j")
            model.check(); settle()
            Tint.write(game, Tint.RHUM)
            model.lookAtAccount()
            assertEquals("rhum", kept, "choisie en jeu, le compte l'apprend")
            kept = "vert"
            model.lookAtAccount()
            assertEquals(Tint.VERT, Tint.read(game), "choisie au panel, le jeu la prend")
            Tint.write(game, Tint.BORDEAUX)
            model.lookAtAccount()
            model.lookAtAccount()
            assertEquals("bordeaux" to Tint.BORDEAUX, kept to Tint.read(game))
        } finally {
            harbour.stop(0)
            Ink.tint = Tint.GOUDRON
        }
    }

    @Test
    fun `marks the site pages and never leaves the site`() {
        val home = URI("https://site.fr/equipage")
        assertEquals("https://site.fr/equipage?dans=launcher&couleur=goudron", address(home, Tint.GOUDRON))
        assertEquals("https://site.fr/e?a=1&dans=launcher&couleur=rhum#b", address(URI("https://site.fr/e?a=1#b"), Tint.RHUM))
        assertTrue(staysOnSite(home, "https://site.fr/carte"))
        for (away in listOf("https://site.fr.mal.fr/", "http://site.fr/", "file:///etc/passwd", "https://x@mal.fr/")) {
            assertFalse(staysOnSite(home, away), away)
        }
    }

    @Test
    fun `dates today by the hour and the rest by the day`() {
        val noon = 1798372800000 // 2026-12-27 12:00 UTC
        assertEquals("12:00", shortDate(noon, ZoneOffset.UTC, LocalDate.of(2026, 12, 27)))
        assertEquals("27/12", shortDate(noon, ZoneOffset.UTC, LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun `one press signs in, installs and plays, without the official launcher`(@TempDir dir: Path) = runBlocking {
        val direct = FakeDirect(known = false)
        val model = model(this, dir, withMinecraft = false, direct = direct)
        model.check(); settle()
        model.act(); settle()
        assertEquals(Game.UpToDate, model.game, "la partie est finie, tout est prêt pour la suivante")
        assertEquals("https://microsoft.example", opened.poll().toString())
        assertEquals("Morvan", model.options.microsoft)
        assertEquals(0, forge.installs)

        model.act(); settle()
        assertTrue(opened.isEmpty(), "la deuxième fois, on ne se reconnecte pas")
        assertEquals(1, direct.installs)
        model.repair(); settle()
        assertEquals(2, direct.installs)
        assertEquals(Game.UpToDate, model.game)
    }

    @Test
    fun `giving up the sign in installs nothing`(@TempDir dir: Path) = runBlocking {
        val direct = FakeDirect(known = false)
        val model = model(this, dir, direct = direct)
        model.check(); settle()
        model.act()
        withTimeout(5_000) { while (model.game != Game.SigningIn) delay(5) }
        model.act(); settle()
        assertEquals(Game.NotInstalled, model.game)
        assertEquals(0, direct.installs)
    }

    @Test
    fun `the window knows the game is running, then tells a crash without the token`(@TempDir dir: Path) = runBlocking {
        val direct = FakeDirect(known = true, script = "sleep 0.5; exit 1")
        val model = model(this, dir, direct = direct)
        model.check(); settle()
        model.act()
        withTimeout(5_000) { while (model.game != Game.Playing) delay(5) }
        assertTrue(model.isPlaying())
        settle()
        assertFalse(model.isPlaying())
        assertEquals("Le jeu s'est arrêté", model.game.problem())
        assertFalse("secret" in (model.game as Game.Blocked).problem.details)

        direct.script = "exit 143"
        model.act(); settle()
        assertEquals(Game.UpToDate, model.game, "fermé de l'extérieur, ce n'est pas une panne")
    }

    @Test
    fun `the memory chosen here reaches the official launcher too`(@TempDir dir: Path) = runBlocking {
        val model = model(this, dir)
        model.change(Settings(memory = 6)); settle()
        model.check(); settle()
        model.act(); settle()
        assertTrue(Files.readString(dir.resolve("minecraft/launcher_profiles.json")).contains("-Xmx6G"))
        assertEquals(6, model(this, dir).settings.memory, "le choix est gardé")
    }

    @Test
    fun `a small machine starts light, and can have the rest later`(@TempDir dir: Path) = runBlocking {
        val game = Files.createDirectories(dir.resolve("jeu"))
        val site = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex -> ex.sendResponseHeaders(200, 3); ex.responseBody.use { it.write("mod".toByteArray()) } }
            start()
        }
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest("mod".toByteArray()).joinToString("") { "%02x".format(it) }
        fun mod(id: String, extra: Boolean) =
            ModEntry(id, "$id.jar", "http://127.0.0.1:${site.address.port}/$id", sha, 3, extra)
        read = { pack().copy(java = JavaInfo(17, listOf("-Xmx4G")), mods = listOf(mod("navires", false), mod("ambiance", true))) }
        try {
            val model = model(this, dir, machine = 4, suited = Graphics.LEGER)
            model.check(); settle()
            model.act(); settle()
            assertEquals(Game.HandedOver, model.game)
            assertEquals(Graphics.LEGER, model.settings.graphics)
            assertTrue("renderDistance:8" in Files.readAllLines(game.resolve("options.txt")))
            assertTrue(Files.exists(game.resolve("mods/navires.jar")))
            assertFalse(Files.exists(game.resolve("mods/ambiance.jar")))
            assertTrue("-Xmx2G" in Files.readString(dir.resolve("minecraft/launcher_profiles.json")), "4 Go n'y tiennent pas")

            model.check(); settle()
            assertEquals(Game.UpToDate, model.game)
            model.draw(Graphics.BEAU); settle()
            assertEquals(Game.UpdateReady, model.game)
            model.act(); settle()
            assertTrue(Files.exists(game.resolve("mods/ambiance.jar")))
            assertTrue("-Xmx3G" in Files.readString(dir.resolve("minecraft/launcher_profiles.json")), "la mémoire remonte")

            model.draw(Graphics.LEGER); settle()
            model.act(); settle()
            assertFalse(Files.exists(game.resolve("mods/ambiance.jar")), "un mod que l'on a posé se retire")
        } finally {
            site.stop(0)
        }
    }

    @Test
    fun `the settings a player already has are left alone`(@TempDir dir: Path) = runBlocking {
        val options = Files.createDirectories(dir.resolve("jeu")).resolve("options.txt")
        Files.writeString(options, "renderDistance:16\n")
        val model = model(this, dir, suited = Graphics.LEGER)
        model.check(); settle()
        model.act(); settle()
        assertEquals(Game.HandedOver, model.game)
        assertEquals(null, model.settings.graphics)
        assertEquals("renderDistance:16\n", Files.readString(options))
    }

    /** Une capitainerie qui ne sait répondre qu'à « je veux jouer ». */
    private class House(dir: Path, signedIn: Boolean = true) : AutoCloseable {
        var answer = 200 to """{"preuve":"${"a".repeat(64)}"}"""
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex ->
                val (code, body) = if (ex.requestURI.path == "/v1/moi/partie") answer else 200 to "{}"
                ex.sendResponseHeaders(code, body.toByteArray().size.toLong())
                ex.responseBody.use { it.write(body.toByteArray()) }
            }
            start()
        }
        val address = "http://127.0.0.1:${server.address.port}"
        init {
            if (signedIn) Files.writeString(Files.createDirectories(dir.resolve("jeu")).resolve("compte"), "jeton")
        }
        fun verify() {
            answer = 200 to """{"partie":{"jeton":"maison","uuid":"11111111-1111-4111-8111-111111111111","nom":"Anne"}}"""
        }
        override fun close() = server.stop(0)
    }

    private fun housePack(house: House, asked: Boolean = true) = pack().let {
        it.copy(server = it.server.copy(houseAccounts = asked), links = Links(house.address))
    }

    @Test
    fun `the official launcher proves the purchase once, then we play on the house account`(@TempDir dir: Path) = runBlocking {
        House(dir).use { house ->
            read = { housePack(house) }
            val engine = FakeDirect(known = false)
            val model = model(this, dir, engine = engine)
            model.check(); settle()
            val proof = dir.resolve("jeu/waterline-preuve")
            model.act(); settle()
            assertEquals(Game.Proving, model.game)
            assertEquals(listOf(house.address, "a".repeat(64)), Files.readAllLines(proof))
            assertTrue(engine.games.isEmpty())

            house.verify()
            model.act(); settle()
            assertEquals(listOf(Triple("Anne", house.address, true)), engine.games)
            assertFalse(Files.exists(proof), "l'ancienne preuve ne traîne pas")
            assertEquals(1, forge.installs)
            assertEquals(Game.UpToDate, model.game)
            model.repair(); settle()
            assertEquals(2, engine.installs, "on répare le jeu qui sert")
            engine.cut = true
            model.repair(); settle()
            assertEquals("Téléchargement coupé", model.game.problem())
            engine.cut = false
            model.repair(); settle()
            assertEquals(4, engine.installs, "et toujours celui-là après un échec")
            assertEquals(1, forge.installs)
        }
    }

    @Test
    fun `a server still at mojang never gets a house session, but the proof is made ready`(@TempDir dir: Path) = runBlocking {
        House(dir).use { house ->
            read = { housePack(house, asked = false) }
            val direct = FakeDirect(known = true)
            val model = model(this, dir, direct = direct)
            model.check(); settle()
            model.act(); settle()
            assertTrue(Files.exists(dir.resolve("jeu/waterline-preuve")))
            house.verify()
            model.act(); settle()
            house.answer = 503 to "{}"
            model.act(); settle()
            assertEquals(List(3) { Triple("Morvan", null, true) }, direct.games)
        }
    }

    @Test
    fun `proving with a microsoft session does not rush to a server that would refuse it`(@TempDir dir: Path) = runBlocking {
        House(dir).use { house ->
            read = { housePack(house) }
            val direct = FakeDirect(known = true)
            val model = model(this, dir, direct = direct)
            model.check(); settle()
            model.act(); settle()
            assertEquals(listOf(Triple("Morvan", null, false)), direct.games)
        }
    }

    @Test
    fun `a house that will not open says why before installing anything`(@TempDir dir: Path) = runBlocking {
        House(dir, signedIn = false).use { house ->
            read = { housePack(house) }
            val model = model(this, dir, engine = FakeDirect(known = false))
            model.check(); settle()
            model.act(); settle()
            assertEquals("Connectez-vous avec Discord", model.game.problem())
            Files.writeString(dir.resolve("jeu/compte"), "jeton")
            house.answer = 403 to """{"erreur":"Non."}"""
            model.act(); settle()
            assertEquals("Compte refusé", model.game.problem())
            house.answer = 503 to "{}"
            model.act(); settle()
            assertEquals("Comptes injoignables", model.game.problem())
            assertFalse(Files.exists(dir.resolve("jeu/mods")))
        }
    }
}

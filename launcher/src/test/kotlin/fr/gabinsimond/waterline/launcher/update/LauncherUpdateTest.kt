package fr.gabinsimond.waterline.launcher.update

import com.sun.net.httpserver.HttpServer
import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.manifest.ManifestException
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LauncherUpdateTest {

    @TempDir
    lateinit var root: Path

    private val dir get() = root.resolve("launcher")
    private val files = mutableMapOf<String, ByteArray>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val body = files[exchange.requestURI.path.drop(1)]
            exchange.sendResponseHeaders(if (body == null) 404 else 200, body?.size?.toLong() ?: -1)
            exchange.responseBody.use { if (body != null) it.write(body) }
        }
        start()
    }
    private val keys = ManifestSignature.generateKeyPair()
    private val manifestUrl get() = "http://127.0.0.1:${server.address.port}/manifest.json"

    @AfterEach
    fun stop() = server.stop(0)

    private fun launcher(version: String = "0.8.0", target: String = "linux-x64") =
        LauncherUpdate(dir, LauncherVersion.parse(version), target, publicKey = keys.second)

    /** Le vrai manifeste n'accepte que du https : l'adresse du jar est remplacée au téléchargement. */
    private fun announce(version: String, content: String, url: String = "https://pack/launcher.jar") {
        val bytes = content.toByteArray()
        files["launcher.jar"] = bytes
        val manifest = """{"schema": 99, "launcher": {"version": "$version", "files": {"linux-x64":
            {"url": "$url", "sha256": "${Digest.sha256(bytes)}", "size": ${bytes.size}}}}}""".toByteArray()
        files["manifest.json"] = manifest
        files["manifest.json.sig"] = ManifestSignature.sign(manifest, keys.first)
    }

    private fun Newer.served() = Newer(
        version, manifestUrl.replace("manifest.json", "launcher.jar"), sha256, size, jar, manifest, signature)

    private fun update() = launcher().run { install(offered(manifestUrl)!!.served()) }

    @Test
    fun `takes a newer version and finds it again without the network`() {
        announce("0.9.0", "neuf")
        var seen = 0L
        launcher().run { install(offered(manifestUrl)!!.served()) { seen = it } }
        server.stop(0)

        val found = launcher().installed()!!
        assertEquals("0.9.0", found.version.toString())
        assertEquals("neuf", Files.readString(found.jar))
        assertEquals(4, seen)
    }

    @Test
    fun `leaves the same version and older ones alone`() {
        for (version in listOf("0.8.0", "0.7.9")) {
            announce(version, "x")
            assertNull(launcher().offered(manifestUrl))
        }
    }

    @Test
    fun `says nothing when there is no file for this machine`() {
        announce("0.9.0", "neuf")
        assertNull(launcher(target = "macos-arm64").offered(manifestUrl))
    }

    @Test
    fun `says nothing when the pack does not announce any launcher`() {
        files["manifest.json"] = "{}".toByteArray()
        files["manifest.json.sig"] = ManifestSignature.sign("{}".toByteArray(), keys.first)
        assertNull(launcher().offered(manifestUrl))
    }

    @Test
    fun `refuses an announcement signed by someone else`() {
        announce("0.9.0", "neuf")
        files["manifest.json"] = files["manifest.json"]!! + ' '.code.toByte()
        assertNull(launcher().offered(manifestUrl))
    }

    @Test
    fun `refuses an address that is not https`() {
        announce("0.9.0", "neuf", url = "http://pack/launcher.jar")
        assertThrows(ManifestException::class.java) { launcher().offered(manifestUrl) }
    }

    @Test
    fun `keeps nothing of a download that does not match`() {
        announce("0.9.0", "neuf")
        val newer = launcher().offered(manifestUrl)!!.served()
        files["launcher.jar"] = "faux".toByteArray()
        assertThrows(DownloadException::class.java) { launcher().install(newer) }
        assertNull(launcher().installed())
        assertFalse(Files.exists(newer.jar))
    }

    @Test
    fun `ignores an installed version that was damaged`() {
        announce("0.9.0", "neuf")
        update()
        Files.writeString(launcher().installed()!!.jar, "casé")
        assertNull(launcher().installed())
    }

    @Test
    fun `removes the previous version once the next one is there`() {
        announce("0.9.0", "neuf")
        update()
        val old = launcher().installed()!!.jar
        announce("0.10.0", "plus neuf")
        update()
        assertFalse(Files.exists(old))
        assertTrue(Files.exists(launcher().installed()!!.jar))
    }

    @Test
    fun `gives up on a version that failed to open twice, and takes the next one`() {
        announce("0.9.0", "cassé")
        update()
        repeat(2) { launcher().run { trying(installed()!!) } }
        assertNull(launcher().installed())
        assertNull(launcher().offered(manifestUrl))

        announce("0.9.1", "réparé")
        assertNotNull(launcher().offered(manifestUrl))
    }

    @Test
    fun `a window that holds clears the count`() {
        announce("0.9.0", "neuf")
        update()
        repeat(5) {
            launcher().run { trying(installed()!!) }
            LauncherUpdate.confirm(dir, LauncherVersion.parse("0.9.0"))
        }
        assertNotNull(launcher().installed())
    }

    @Test
    fun `the window of another version does not clear it`() {
        announce("0.9.0", "cassé")
        update()
        repeat(2) {
            launcher().run { installed()?.let { trying(it) } }
            LauncherUpdate.confirm(dir, LauncherVersion.parse("0.8.0"))
        }
        assertNull(launcher().installed())
    }

    @Test
    fun `names the target like the build does`() {
        assertEquals("macos-x64", LauncherUpdate.targetOfThisMachine(Os.MACOS, "x86_64"))
        assertEquals("macos-arm64", LauncherUpdate.targetOfThisMachine(Os.MACOS, "aarch64"))
        assertEquals("windows-x64", LauncherUpdate.targetOfThisMachine(Os.WINDOWS, "amd64"))
    }
}

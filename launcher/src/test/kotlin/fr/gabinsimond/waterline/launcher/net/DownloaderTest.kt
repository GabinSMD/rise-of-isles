package fr.gabinsimond.waterline.launcher.net

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class DownloaderTest {

    private lateinit var server: HttpServer
    private lateinit var base: String
    private var hits = 0

    private val payload = "contenu du fichier".toByteArray()

    private fun sha1(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    @BeforeEach
    fun start() {
        hits = 0
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ok") { ex ->
            hits++
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/missing") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `fetches bytes`() {
        assertArrayEquals(payload, Downloader().fetch("$base/ok"))
    }

    @Test
    fun `downloads to a file`(@TempDir dir: Path) {
        val target = dir.resolve("a").resolve("b.bin")
        Downloader().download("$base/ok", target)
        assertArrayEquals(payload, Files.readAllBytes(target))
    }

    @Test
    fun `verifies the sha1 when given`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        Downloader().download("$base/ok", target, expectedSha1 = sha1(payload))
        assertTrue(Files.exists(target))
    }

    @Test
    fun `refuses a file whose digest is wrong and leaves nothing behind`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        assertThrows(DownloadException::class.java) {
            Downloader().download("$base/ok", target, expectedSha1 = "0".repeat(40))
        }
        assertTrue(Files.notExists(target), "aucun fichier à moitié écrit ne doit subsister")
    }

    @Test
    fun `reports a http error`(@TempDir dir: Path) {
        val e = assertThrows(DownloadException::class.java) {
            Downloader().download("$base/missing", dir.resolve("x.bin"))
        }
        assertTrue(e.message!!.contains("404"))
    }

    @Test
    fun `does not refetch a file already conforming`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        val downloader = Downloader()
        downloader.download("$base/ok", target, expectedSha1 = sha1(payload))
        downloader.download("$base/ok", target, expectedSha1 = sha1(payload))
        assertEquals(1, hits, "le second appel doit se contenter du fichier présent")
    }

    @Test
    fun `refetches a file present but corrupt`(@TempDir dir: Path) {
        val target = dir.resolve("b.bin")
        Files.createDirectories(dir)
        Files.write(target, "abîmé".toByteArray())

        Downloader().download("$base/ok", target, expectedSha1 = sha1(payload))

        assertArrayEquals(payload, Files.readAllBytes(target))
        assertEquals(1, hits)
    }
}

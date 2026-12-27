package fr.gabinsimond.waterline.launcher.install

import com.sun.net.httpserver.HttpServer
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.net.Downloader
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class MojangInstallerTest {

    private lateinit var server: HttpServer
    private lateinit var base: String

    private val clientJar = "faux jar client".toByteArray()
    private val libJar = "fausse bibliotheque".toByteArray()
    private val assetBytes = "faux asset".toByteArray()

    private fun sha1(b: ByteArray) =
        MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private fun serve(path: String, body: () -> ByteArray) {
        server.createContext(path) { ex ->
            val bytes = body()
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
    }

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        base = "http://127.0.0.1:${server.address.port}"

        serve("/client.jar") { clientJar }
        serve("/lib.jar") { libJar }
        // Le contexte « /res » capte aussi « /res/7f/7f27… » : HttpServer route par préfixe,
        // ce qui suffit à servir n'importe quel objet sans le connaître à l'avance.
        serve("/res") { assetBytes }
        serve("/index.json") {
            """{ "objects": { "icons/a.png": { "hash": "${sha1(assetBytes)}", "size": ${assetBytes.size} } } }"""
                .toByteArray()
        }
        serve("/profile.json") {
            """
            {
              "id": "1.20.1",
              "mainClass": "net.minecraft.client.main.Main",
              "assetIndex": { "id": "5", "url": "$base/index.json", "sha1": "", "size": 1,
                              "totalSize": 1 },
              "downloads": { "client": { "url": "$base/client.jar", "sha1": "${sha1(clientJar)}",
                                         "size": ${clientJar.size} } },
              "libraries": [
                { "name": "a.b:c:1",
                  "downloads": { "artifact": { "path": "a/b/c/1/c-1.jar", "url": "$base/lib.jar",
                                               "sha1": "${sha1(libJar)}", "size": ${libJar.size} } } },
                { "name": "d.e:f:1",
                  "rules": [ { "action": "allow", "os": { "name": "windows" } } ],
                  "downloads": { "artifact": { "path": "d/e/f/1/f-1.jar", "url": "$base/lib.jar",
                                               "sha1": "${sha1(libJar)}", "size": ${libJar.size} } } }
              ]
            }
            """.trimIndent().toByteArray()
        }
    }

    @AfterEach
    fun stop() = server.stop(0)

    private fun installer(root: Path) =
        MojangInstaller(root, Downloader(), Platform(Os.MACOS, "aarch64"), "$base/res")

    @Test
    fun `installs the client jar under its version`(@TempDir root: Path) {
        val installer = installer(root)
        installer.installClient(installer.readProfile("$base/profile.json"))
        assertTrue(Files.isRegularFile(root.resolve("versions/1.20.1/1.20.1.jar")))
    }

    @Test
    fun `installs only the libraries allowed on this platform`(@TempDir root: Path) {
        val installer = installer(root)
        val classpath = installer.installLibraries(installer.readProfile("$base/profile.json"))

        assertEquals(1, classpath.size, "la bibliothèque Windows ne doit pas être posée")
        assertTrue(Files.isRegularFile(root.resolve("libraries/a/b/c/1/c-1.jar")))
        assertTrue(Files.notExists(root.resolve("libraries/d/e/f/1/f-1.jar")))
    }

    @Test
    fun `installs assets by hash and reports progress`(@TempDir root: Path) {
        val installer = installer(root)
        var seen = 0
        installer.installAssets(installer.readProfile("$base/profile.json")) { done, _ -> seen = done }

        val hash = sha1(assetBytes)
        assertTrue(Files.isRegularFile(root.resolve("assets/objects/${hash.take(2)}/$hash")))
        assertTrue(Files.isRegularFile(root.resolve("assets/indexes/5.json")))
        assertEquals(1, seen)
    }

    @Test
    fun `a second install downloads nothing more`(@TempDir root: Path) {
        val installer = installer(root)
        val profile = installer.readProfile("$base/profile.json")
        installer.installClient(profile)
        val before = Files.getLastModifiedTime(root.resolve("versions/1.20.1/1.20.1.jar"))
        installer.installClient(profile)
        assertEquals(before, Files.getLastModifiedTime(root.resolve("versions/1.20.1/1.20.1.jar")))
    }
}

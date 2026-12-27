package fr.gabinsimond.waterline.launcher.install

import com.sun.net.httpserver.HttpServer
import fr.gabinsimond.waterline.launcher.manifest.JavaInfo
import fr.gabinsimond.waterline.launcher.manifest.MinecraftInfo
import fr.gabinsimond.waterline.launcher.manifest.ModEntry
import fr.gabinsimond.waterline.launcher.manifest.PackInfo
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.manifest.ServerInfo
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.plan.hasWork
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PackInstallerTest {

    private lateinit var server: HttpServer
    private val files = mutableMapOf<String, ByteArray>()

    @BeforeEach
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            val body = files[ex.requestURI.path.drop(1)]
            ex.sendResponseHeaders(if (body == null) 404 else 200, body?.size?.toLong() ?: -1)
            ex.responseBody.use { out -> body?.let { out.write(it) } }
        }
        server.start()
    }

    @AfterEach
    fun stop() = server.stop(0)

    private fun url(name: String) = "http://127.0.0.1:${server.address.port}/$name"

    private fun mod(name: String, content: String): ModEntry {
        files[name] = content.toByteArray()
        return ModEntry(name, name, url(name), Digest.sha256(content.toByteArray()), content.length.toLong())
    }

    private fun pack(version: Int, vararg mods: ModEntry, requires: String = "0.1.0") = PackManifest(
        1, PackInfo(version, "2026-12-27T00:00:00Z"), requires, MinecraftInfo("1.20.1", "47.4.2"),
        ServerInfo("waterline", 25565, "banc"), JavaInfo(17), mods.toList())

    private fun mods(root: Path) = Files.list(root.resolve("mods")).use { s -> s.map { it.name }.toList().toSet() }

    @Test
    fun `installs, then updates without touching the player's own mods`(@TempDir root: Path) {
        val installer = PackInstaller(root, Downloader())
        installer.installMods(pack(1, mod("a-1.jar", "a1"), mod("b.jar", "b")))
        Files.writeString(root.resolve("mods/minimap.jar"), "à moi")

        val next = pack(2, mod("a-2.jar", "a2"), mod("b.jar", "b"))
        val seen = mutableListOf<String>()
        installer.installMods(next) { file, done, total -> seen += "$file $done/$total" }

        assertEquals(setOf("a-2.jar", "b.jar", "minimap.jar"), mods(root))
        assertEquals(listOf("a-2.jar 0/1"), seen)
        assertEquals(2, installer.state.packVersion)
        assertFalse(installer.plan(next).hasWork())
    }

    @Test
    fun `a download that fails leaves the previous pack whole`(@TempDir root: Path) {
        val installer = PackInstaller(root, Downloader())
        installer.installMods(pack(1, mod("a-1.jar", "a1")))
        val missing = mod("b.jar", "b").also { files.remove("b.jar") }

        assertThrows(DownloadException::class.java) {
            installer.installMods(pack(2, mod("a-2.jar", "a2"), missing))
        }
        assertEquals(setOf("a-1.jar"), mods(root))
        assertEquals(1, installer.state.packVersion)
    }

    @Test
    fun `remembers forge across an update`(@TempDir root: Path) {
        val installer = PackInstaller(root, Downloader())
        installer.installMods(pack(1, mod("a.jar", "a")))
        installer.rememberForge("1.20.1-47.4.2")
        installer.installMods(pack(2, mod("a.jar", "bis")))
        assertEquals("1.20.1-47.4.2", installer.state.forge)
    }

    @Test
    fun `refuses more than the disk can hold`(@TempDir root: Path) {
        val huge = mod("a.jar", "a").copy(size = Long.MAX_VALUE / 2)
        assertThrows(DiskFull::class.java) { PackInstaller(root, Downloader()).installMods(pack(1, huge)) }
    }

    private val keys = ManifestSignature.generateKeyPair()

    private fun publish(manifest: PackManifest): PackSource {
        val bytes = Json.encodeToString(PackManifest.serializer(), manifest).toByteArray()
        files["manifest.json"] = bytes
        files["manifest.json.sig"] = ManifestSignature.sign(bytes, keys.first)
        return PackSource(url("manifest.json"), Downloader(), keys.second)
    }

    @Test
    fun `reads a signed pack`() = assertEquals(4, publish(pack(4)).read().pack.version)

    @Test
    fun `refuses a pack signed by someone else`() {
        val source = publish(pack(4))
        files["manifest.json"] = files["manifest.json"]!! + ' '.code.toByte()
        assertThrows(PackRefused.NotAuthentic::class.java) { source.read() }
    }

    @Test
    fun `refuses a pack made for a newer launcher`() {
        val refused = assertThrows(PackRefused.LauncherTooOld::class.java) {
            publish(pack(4, requires = "99.0.0")).read()
        }
        assertEquals("99.0.0", refused.required.toString())
    }
}

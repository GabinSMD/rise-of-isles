package fr.gabinsimond.waterline.launcher.tool

import fr.gabinsimond.waterline.launcher.manifest.ManifestException
import fr.gabinsimond.waterline.launcher.manifest.ManifestReader
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import java.nio.file.Path
import kotlin.io.path.writeBytes
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class ManifestToolTest {

    private val template = """
        {
          "schema": 1,
          "pack": { "version": 7, "published": "2026-08-09T14:00:00Z", "notes": "essai" },
          "requiresLauncher": "0.1.0",
          "minecraft": { "version": "1.20.1", "forge": "47.4.2" },
          "server": { "host": "waterline", "port": 25565, "name": "Banc d'essai" },
          "java": { "major": 17, "args": ["-Xmx4G"] },
          "mods": [
            { "id": "waterline", "file": "waterline.jar",
              "url": "https://waterline/files/waterline.jar",
              "sha256": "${"0".repeat(64)}", "size": 0 }
          ]
        }
    """.trimIndent()

    @Test
    fun `stamps the real digest and size of each file`(@TempDir dir: Path) {
        val bytes = "contenu du jar".toByteArray()
        dir.resolve("waterline.jar").writeBytes(bytes)

        val stamped = ManifestTool.stamp(template, dir)
        val manifest = ManifestReader.read(stamped.toByteArray())

        assertEquals(Digest.sha256(bytes), manifest.mods[0].sha256)
        assertEquals(bytes.size.toLong(), manifest.mods[0].size)
    }

    @Test
    fun `leaves everything else untouched`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())

        val manifest = ManifestReader.read(ManifestTool.stamp(template, dir).toByteArray())

        assertEquals(7, manifest.pack.version)
        assertEquals("47.4.2", manifest.minecraft.forge)
        assertEquals(listOf("-Xmx4G"), manifest.java.args)
        assertEquals("https://waterline/files/waterline.jar", manifest.mods[0].url)
    }

    @Test
    fun `fails loudly when a declared file is missing`(@TempDir dir: Path) {
        val e = assertThrows(ManifestException::class.java) { ManifestTool.stamp(template, dir) }
        assertTrue(e.message!!.contains("waterline.jar"))
    }

    @Test
    fun `a stamped manifest survives a sign and verify round trip`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())
        val stamped = ManifestTool.stamp(template, dir).toByteArray()

        val (priv, pub) = ManifestSignature.generateKeyPair()
        val signature = ManifestSignature.sign(stamped, priv)

        assertTrue(ManifestSignature.verify(stamped, signature, pub))
    }

    @Test
    fun `the stamped output is itself a readable manifest`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())
        ManifestReader.read(ManifestTool.stamp(template, dir).toByteArray())
    }

    @Test
    fun `stamps the launcher when its jar is there, and keeps it otherwise`(@TempDir dir: Path) {
        dir.resolve("waterline.jar").writeBytes("x".toByteArray())
        val announced = template.trimEnd().removeSuffix("}") + """, "launcher": { "version": "0.9.0", "files": {
            "macos-x64": { "url": "https://waterline/files/launcher-mac.jar", "sha256": "${"0".repeat(64)}", "size": 0 } } } }"""
        val bytes = "launcher".toByteArray()

        val kept = ManifestReader.read(ManifestTool.stamp(announced, dir).toByteArray()).launcher!!
        assertEquals("0".repeat(64), kept.files["macos-x64"]!!.sha256)

        dir.resolve("launcher-mac.jar").writeBytes(bytes)
        val stamped = ManifestReader.read(ManifestTool.stamp(announced, dir).toByteArray()).launcher!!
        assertEquals("0.9.0", stamped.version)
        assertEquals(Digest.sha256(bytes), stamped.files["macos-x64"]!!.sha256)
        assertEquals(bytes.size.toLong(), stamped.files["macos-x64"]!!.size)
    }
}

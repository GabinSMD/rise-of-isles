package fr.gabinsimond.waterline.launcher.install

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class UnzipTest {

    private fun zip(target: Path, entries: Map<String, String>): Path {
        ZipOutputStream(Files.newOutputStream(target)).use { out ->
            for ((name, content) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(content.toByteArray())
                out.closeEntry()
            }
        }
        return target
    }

    @Test
    fun `flattens native libraries and drops their metadata`(@TempDir dir: Path) {
        // La disposition réelle d'un jar de natives LWJGL 3.3.1.
        val archive = zip(dir.resolve("natives.jar"), mapOf(
            "macos/x64/org/lwjgl/liblwjgl.dylib" to "binaire",
            "macos/x64/org/lwjgl/liblwjgl.dylib.sha1" to "empreinte",
            "macos/x64/org/lwjgl/liblwjgl.dylib.git" to "revision",
            "macos/x64/org/lwjgl/openal/libopenal.dylib" to "binaire",
            "META-INF/MANIFEST.MF" to "manifeste",
        ))
        val out = dir.resolve("natives")

        Unzip.nativesInto(archive, out)

        assertTrue(Files.isRegularFile(out.resolve("liblwjgl.dylib")),
            "la JVM cherche les bibliothèques à plat dans java.library.path")
        assertTrue(Files.isRegularFile(out.resolve("libopenal.dylib")))
        assertFalse(Files.exists(out.resolve("liblwjgl.dylib.sha1")))
        assertFalse(Files.exists(out.resolve("macos")), "aucune arborescence reproduite")
        assertEquals(2, Files.list(out).use { it.count() }.toInt())
    }

    @Test
    fun `keeps windows and linux libraries too`(@TempDir dir: Path) {
        val archive = zip(dir.resolve("n.jar"), mapOf(
            "windows/x64/lwjgl.dll" to "b",
            "linux/x64/liblwjgl.so" to "b",
        ))
        val out = dir.resolve("natives")

        Unzip.nativesInto(archive, out)

        assertTrue(Files.isRegularFile(out.resolve("lwjgl.dll")))
        assertTrue(Files.isRegularFile(out.resolve("liblwjgl.so")))
    }

    @Test
    fun `the general unzip refuses an entry escaping its directory`(@TempDir dir: Path) {
        val archive = zip(dir.resolve("evil.zip"), mapOf("../evade.txt" to "x"))
        assertThrows(IllegalArgumentException::class.java) {
            Unzip.into(archive, dir.resolve("out"))
        }
    }

    @Test
    fun `the general unzip preserves the tree`(@TempDir dir: Path) {
        val archive = zip(dir.resolve("a.zip"), mapOf("a/b/c.txt" to "contenu"))
        val out = dir.resolve("out")

        Unzip.into(archive, out)

        assertEquals("contenu", Files.readString(out.resolve("a/b/c.txt")))
    }
}

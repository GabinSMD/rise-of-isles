package fr.gabinsimond.waterline.launcher.verify

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class DigestTest {

    @Test
    fun `matches the known digest of the empty input`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Digest.sha256(ByteArray(0)))
    }

    @Test
    fun `matches the known digest of abc`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Digest.sha256("abc".toByteArray()))
    }

    @Test
    fun `hashes a file the same as its bytes`(@TempDir dir: Path) {
        val content = ByteArray(200_000) { (it % 251).toByte() }
        val file = dir.resolve("big.bin")
        file.writeBytes(content)
        assertEquals(Digest.sha256(content), Digest.sha256(file))
    }

    @Test
    fun `inventories a directory by file name`(@TempDir dir: Path) {
        dir.resolve("a.jar").writeBytes("aaa".toByteArray())
        dir.resolve("b.jar").writeBytes("bbb".toByteArray())

        val inventory = Digest.inventory(dir)

        assertEquals(setOf("a.jar", "b.jar"), inventory.keys)
        assertEquals(Digest.sha256("aaa".toByteArray()), inventory["a.jar"])
    }

    @Test
    fun `ignores subdirectories`(@TempDir dir: Path) {
        dir.resolve("a.jar").writeBytes("aaa".toByteArray())
        dir.resolve("sub").createDirectories()
        dir.resolve("sub").resolve("c.jar").writeBytes("ccc".toByteArray())

        assertEquals(setOf("a.jar"), Digest.inventory(dir).keys)
    }

    @Test
    fun `an absent directory inventories as empty`(@TempDir dir: Path) {
        assertTrue(Digest.inventory(dir.resolve("pas-la")).isEmpty())
    }

    @Test
    fun `produces lower case hexadecimal`() {
        assertTrue(Digest.sha256("x".toByteArray()).all { it in "0123456789abcdef" })
    }
}

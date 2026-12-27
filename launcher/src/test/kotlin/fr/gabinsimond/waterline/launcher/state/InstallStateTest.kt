package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Path
import kotlin.io.path.writeText
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

class InstallStateTest {

    @Test
    fun `round trips through a file`(@TempDir dir: Path) {
        val path = dir.resolve("state.json")
        val state = InstallState(packVersion = 7, files = setOf("a.jar", "b.jar"))

        InstallState.write(path, state)

        assertEquals(state, InstallState.read(path))
    }

    @Test
    fun `an absent file reads as an empty state`(@TempDir dir: Path) {
        val state = InstallState.read(dir.resolve("jamais-ecrit.json"))
        assertEquals(0, state.packVersion)
        assertTrue(state.files.isEmpty())
    }

    @Test
    fun `a corrupt file reads as an empty state rather than throwing`(@TempDir dir: Path) {
        val path = dir.resolve("state.json")
        path.writeText("{ ceci n'est pas du json")
        assertTrue(InstallState.read(path).files.isEmpty())
    }

    @Test
    fun `knows which files it placed`() {
        val state = InstallState(files = setOf("waterline.jar"))
        assertTrue(state.owns("waterline.jar"))
        assertFalse(state.owns("minimap.jar"))
    }

    @Test
    fun `an empty state owns nothing`() {
        assertFalse(InstallState().owns("waterline.jar"))
    }

    @Test
    fun `creates missing parent directories when writing`(@TempDir dir: Path) {
        val path = dir.resolve("a").resolve("b").resolve("state.json")
        InstallState.write(path, InstallState(files = setOf("x.jar")))
        assertEquals(setOf("x.jar"), InstallState.read(path).files)
    }
}

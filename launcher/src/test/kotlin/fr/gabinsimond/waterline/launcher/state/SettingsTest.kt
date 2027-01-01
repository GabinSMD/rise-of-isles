package fr.gabinsimond.waterline.launcher.state

import fr.gabinsimond.waterline.launcher.launch.memoryGigabytes
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SettingsTest {

    @Test
    fun `choices come back, and a damaged file means the defaults`(@TempDir dir: Path) {
        val file = dir.resolve("a/reglages.json")
        assertEquals(Settings(), Settings.read(file))
        Settings.write(file, Settings(6, joinServer = false))
        assertEquals(Settings(6, joinServer = false), Settings.read(file))
        Files.writeString(file, """{"memory":5,"graphics":"SUBLIME"}""")
        assertEquals(Settings(5), Settings.read(file), "un niveau inconnu n'emporte pas le reste")
        Files.writeString(file, "{")
        assertEquals(Settings(), Settings.read(file))
    }

    @Test
    fun `the machine keeps half of its memory`() {
        assertEquals(listOf(3, 4, 8, 16), listOf(4, 8, 16, 64).map { Settings.mostMemory(it) })
        assertEquals(4, listOf("-XX:+UseG1GC", "-Xmx4G").memoryGigabytes())
        assertEquals(3, listOf("-Xmx3072m").memoryGigabytes())
        assertNull(listOf("-Xms1G").memoryGigabytes())
    }
}

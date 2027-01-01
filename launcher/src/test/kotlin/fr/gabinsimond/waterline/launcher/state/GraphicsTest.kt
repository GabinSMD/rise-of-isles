package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class GraphicsTest {

    @Test
    fun `a level changes its own lines and leaves the player's`(@TempDir dir: Path) {
        val file = dir.resolve("options.txt")
        Files.writeString(file, "version:3465\nrenderDistance:12\nfov:0.4\nkey_key.jump:key.keyboard.space\nlastServer:a:25565\n")
        Graphics.LEGER.write(dir)
        val light = Files.readAllLines(file)
        assertEquals("renderDistance:8", light[1], "à sa place")
        assertTrue(light.containsAll(listOf(
            "version:3465", "fov:0.4", "key_key.jump:key.keyboard.space", "lastServer:a:25565", "renderClouds:\"false\"")))
        assertTrue("trainees_de_vent = 30" in Files.readString(dir.resolve("config/waterline-client.toml")))

        Graphics.EQUILIBRE.write(dir)
        val back = Files.readAllLines(file)
        assertEquals(light.map { it.substringBefore(':') }, back.map { it.substringBefore(':') }, "les mêmes lignes")
        assertTrue("renderDistance:10" in back)
        assertTrue("trainees_de_vent = 100" in Files.readString(dir.resolve("config/waterline-client.toml")))
    }

    @Test
    fun `a new player has no settings yet, and a small machine is told so`(@TempDir dir: Path) {
        assertFalse(Graphics.isSet(dir))
        Graphics.BEAU.write(dir)
        assertTrue(Graphics.isSet(dir))
        assertEquals(Graphics.LEGER, Graphics.advised(8, 8))
        assertEquals(Graphics.LEGER, Graphics.advised(16, 4))
        assertEquals(Graphics.EQUILIBRE, Graphics.advised(16, 8))
        assertEquals(listOf(2, 3), listOf(4, 8).map { Graphics.memory(it) })
    }
}

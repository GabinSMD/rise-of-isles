package fr.gabinsimond.waterline.launcher.server

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SkinsTest {

    private val image = byteArrayOf(1, 2, 3)
    private var asked = 0

    private val mojang = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            asked++
            val here = "http://127.0.0.1:${address.port}"
            val textures = """{"textures":{"SKIN":{"url":"$here/image","metadata":{"model":"slim"}}}}"""
            val body = when (ex.requestURI.path) {
                "/noms/morvan" -> """{"id":"abc","name":"Morvan"}""".toByteArray()
                "/profils/abc" -> ("""{"id":"abc","name":"Morvan","properties":[{"name":"textures","value":"""" +
                    Base64.getEncoder().encodeToString(textures.toByteArray()) + "\"}]}").toByteArray()
                "/image" -> image
                else -> null
            }
            ex.sendResponseHeaders(if (body == null) 404 else 200, body?.size?.toLong() ?: -1)
            body?.let { ex.responseBody.write(it) }
            ex.close()
        }
        start()
    }

    @AfterEach
    fun stop() = mojang.stop(0)

    private fun skins(dir: Path) = "http://127.0.0.1:${mojang.address.port}".let { Skins(dir, "$it/noms/", "$it/profils/") }

    @Test
    fun `a skin is asked once and kept for the next start`(@TempDir dir: Path) {
        val skin = skins(dir).ask("morvan")!!
        assertEquals("Morvan", skin.name)
        assertTrue(skin.slim)
        mojang.stop(0)
        assertArrayEquals(image, skins(dir).remembered("MORVAN")!!.png)
        assertNull(skins(dir).remembered("Anne"), "le skin d'un autre ne sert pas")
        assertNull(skins(dir).ask("morvan"), "une panne ne lève rien")
    }

    @Test
    fun `an impossible name never leaves the machine`(@TempDir dir: Path) {
        assertNull(skins(dir).ask("../profils/abc"))
        assertEquals(0, asked)
    }

    @Test
    fun `the game's own log says who played last`(@TempDir dir: Path) {
        assertNull(Skins.lastPlayer(dir))
        Files.createDirectories(dir.resolve("logs"))
        Files.writeString(dir.resolve("logs/latest.log"),
            "[12:00:00] [main/INFO]: rien\n[12:00:01] [Render thread/INFO] [minecraft/Minecraft]: Setting user: Morvan\n")
        assertEquals("Morvan", Skins.lastPlayer(dir))
    }
}

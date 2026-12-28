package fr.gabinsimond.waterline.launcher.launch

import fr.gabinsimond.waterline.launcher.manifest.JavaInfo
import fr.gabinsimond.waterline.launcher.manifest.MinecraftInfo
import fr.gabinsimond.waterline.launcher.manifest.PackInfo
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.manifest.ServerInfo
import fr.gabinsimond.waterline.launcher.microsoft.Session
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.state.Settings
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Avec les vrais profils de Mojang et de Forge. Le jeu lui-même a été ouvert à la main, le 28/12/2026. */
class DirectGameTest {

    private val manifest = PackManifest(
        1, PackInfo(1, ""), "0.1.0", MinecraftInfo("1.20.1", "47.4.2"), ServerInfo("jeu.example.org", 25565, "x"),
        JavaInfo(Runtime.version().feature(), listOf("-Xmx4G", "-XX:+UseG1GC")), emptyList())
    private val session = Session("Morvan", UUID(1, 2), "secret")

    private fun command(dir: Path, settings: Settings, os: Os = Os.MACOS, house: String? = null): List<String> {
        for (id in listOf("1.20.1" to "vanilla-1.20.1", "1.20.1-forge-47.4.2" to "forge-1.20.1-47.4.2")) {
            val target = dir.resolve("moteur/versions/${id.first}/${id.first}.json")
            Files.createDirectories(target.parent)
            Files.write(target, javaClass.getResourceAsStream("/profiles/${id.second}.json")!!.readBytes())
        }
        return DirectGame(dir.resolve("moteur"), dir, Downloader(), Platform(os, "x86_64")).command(manifest, session, settings, house)
    }

    private fun List<String>.after(flag: String) = get(indexOf(flag) + 1)

    @Test
    fun `one command leads straight to the server`(@TempDir dir: Path) {
        val command = command(dir, Settings())
        assertEquals("jeu.example.org:25565", command.after("--quickPlayMultiplayer"))
        assertEquals("Morvan", command.after("--username"))
        assertEquals("secret", command.after("--accessToken"))
        assertEquals(dir.toString(), command.after("--gameDir"))
        assertTrue("-XstartOnFirstThread" in command, "sans quoi la fenêtre ne s'ouvre pas sur Mac")
        assertFalse(command.any { "\${" in it }, "un paramètre est resté vide")
        assertEquals(1, command.count { it == "-cp" })
    }

    @Test
    fun `each library is loaded once and the client carries the name forge expects`(@TempDir dir: Path) {
        val classpath = command(dir, Settings()).after("-cp").split(File.pathSeparator).map { Path.of(it) }
        assertTrue(classpath.all { it.isAbsolute }, "${classpath.filter { !it.isAbsolute }}")
        assertEquals("1.20.1-forge-47.4.2.jar", classpath.last().fileName.toString())
        val modules = classpath.dropLast(1)
            .map { it.parent.parent to it.fileName.toString().replace(it.parent.fileName.toString(), "") }
        assertEquals(modules.size, modules.toSet().size, "module en double : ${modules.groupBy { it }.filter { it.value.size > 1 }.keys}")
    }

    @Test
    fun `the player's choices win`(@TempDir dir: Path) {
        val command = command(dir, Settings(memory = 6, joinServer = false), Os.WINDOWS)
        assertEquals(listOf("-Xmx6G"), command.filter { it.startsWith("-Xmx") })
        assertTrue("-XX:+UseG1GC" in command)
        assertFalse("--quickPlayMultiplayer" in command)
    }

    @Test
    fun `only a house session is sent to the harbour`(@TempDir dir: Path) {
        assertFalse(command(dir, Settings()).any { it.startsWith("-javaagent") }, "une session Mojang reste chez Mojang")
        val command = command(dir, Settings(), house = "https://capitainerie.example/")
        val agent = command.single { it.startsWith("-javaagent") }
        assertEquals("-javaagent:${HouseSignIn.file(dir.resolve("moteur"))}=https://capitainerie.example/yggdrasil", agent)
        assertTrue(command.indexOf(agent) < command.indexOf("-cp"), "après la classe principale, Java l'ignorerait")
    }

    @Test
    fun `the last words of a long log are its end`(@TempDir dir: Path) {
        val log = dir.resolve("log")
        Files.write(log, (1..100).map { "ligne $it" })
        assertEquals("ligne 99\nligne 100", tail(log, 2))
        assertEquals("", tail(dir.resolve("absent")))
    }
}

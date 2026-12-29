package fr.gabinsimond.waterline.launcher.official

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir

class OfficialLauncherTest {

    private val existing = """{"profiles":{"mien":{"name":"À moi","type":"custom"}},"settings":{"locale":"fr"},"version":3}"""

    private fun profile(dir: Path, forge: String = "47.4.2") = GameProfile(
        "Rise of Isles", "1.20.1-forge-$forge", dir.resolve("jeu"), listOf("-Xmx4G", "-XX:+UseG1GC"), "Grass")

    private fun read(file: Path) = Json.parseToJsonElement(Files.readString(file)).jsonObject

    @Test
    fun `adds one installation and leaves the rest alone`(@TempDir dir: Path) {
        val file = dir.resolve("launcher_profiles.json")
        Files.writeString(file, existing)
        OfficialLauncher(dir, emptyList()).writeProfile(profile(dir), Instant.EPOCH)

        val before = Json.parseToJsonElement(existing).jsonObject
        val after = read(file)
        assertEquals(before["settings"], after["settings"])
        assertEquals(before["version"], after["version"])
        val profiles = after["profiles"]!!.jsonObject
        assertEquals(before["profiles"]!!.jsonObject["mien"], profiles["mien"])
        val ours = profiles[OfficialLauncher.PROFILE_KEY]!!.jsonObject
        assertEquals("1.20.1-forge-47.4.2", ours["lastVersionId"]!!.jsonPrimitive.content)
        assertEquals("-Xmx4G -XX:+UseG1GC", ours["javaArgs"]!!.jsonPrimitive.content)
        assertEquals("1970-01-01T00:00:00Z", ours["lastUsed"]!!.jsonPrimitive.content)
    }

    @Test
    fun `keeps the memory the player chose and follows the pack version`(@TempDir dir: Path) {
        val file = dir.resolve("launcher_profiles.json")
        Files.writeString(file, """{"profiles":{"rise-of-isles":{"javaArgs":"-Xmx8G","lastVersionId":"vieux"}}}""")
        OfficialLauncher(dir, emptyList()).writeProfile(profile(dir, "47.5.0"))
        val ours = read(file)["profiles"]!!.jsonObject["rise-of-isles"]!!.jsonObject
        assertEquals("-Xmx8G", ours["javaArgs"]!!.jsonPrimitive.content)
        assertEquals("1.20.1-forge-47.5.0", ours["lastVersionId"]!!.jsonPrimitive.content)
    }

    @Test
    fun `undoes what the forge installer does to the list`(@TempDir dir: Path) {
        val file = dir.resolve("launcher_profiles.json")
        val ownForge = """{"profiles":{"forge":{"icon":"à moi","lastVersionId":"vieux"}},"version":3}"""
        for (before in listOf(existing, ownForge)) {
            Files.writeString(file, before)
            OfficialLauncher(dir, emptyList()).keepingInstallations {
                Files.writeString(file, """{"profiles":{"forge":{"icon":"Forge"}},"version":4}""")
            }
            assertEquals(Json.parseToJsonElement(before).jsonObject["profiles"], read(file)["profiles"])
            assertEquals("4", read(file)["version"]!!.jsonPrimitive.content, "le reste suit son cours")
        }
    }

    @Test
    fun `serves the microsoft store launcher too`(@TempDir dir: Path) {
        val store = dir.resolve("launcher_profiles_microsoft_store.json")
        Files.writeString(store, """{"profiles":{}}""")
        OfficialLauncher(dir, emptyList()).writeProfile(profile(dir))
        assertEquals(setOf("rise-of-isles"), read(store)["profiles"]!!.jsonObject.keys)
        assertFalse(Files.exists(dir.resolve("launcher_profiles.json")))
    }

    @Test
    fun `touches nothing when one of the files cannot be read`(@TempDir dir: Path) {
        val good = dir.resolve("launcher_profiles.json")
        Files.writeString(good, existing)
        Files.writeString(dir.resolve("launcher_profiles_microsoft_store.json"), "{ coupé")
        assertThrows(OfficialProfilesUnreadable::class.java) {
            OfficialLauncher(dir, emptyList()).writeProfile(profile(dir))
        }
        assertEquals(existing, Files.readString(good))
    }

    @Test
    fun `says so when the launcher was never opened or cannot be started`(@TempDir dir: Path) {
        val launcher = OfficialLauncher(dir, listOf(listOf("commande-qui-n-existe-pas"), listOf("false")))
        assertFalse(launcher.isPresent())
        assertThrows(OfficialLauncherMissing::class.java) { launcher.writeProfile(profile(dir)) }
        assertThrows(OfficialLauncherMissing::class.java) { launcher.open() }
    }

    @Test
    fun `falls back to the next way of opening it`(@TempDir dir: Path) =
        OfficialLauncher(dir, listOf(listOf("commande-qui-n-existe-pas"), listOf("true"))).open()

    @Test
    @DisabledOnOs(OS.WINDOWS, disabledReason = "le micro ne se règle ainsi que sur Mac")
    fun `starts the launcher itself and follows it until it ends`(@TempDir dir: Path) {
        val launcher = OfficialLauncher(dir, listOf(listOf("true")), fakeProgram(dir))
        assertFalse(launcher.isPlaying())
        launcher.open()
        assertTrue(launcher.isPlaying())
        launcher.open() // le nôtre : on le ramène devant, sans en ouvrir un second

        val game = grandchildren()
        assertEquals(1, game.size)
        ProcessHandle.current().children().forEach { it.destroy() }
        Thread.sleep(500)
        assertTrue(launcher.isPlaying(), "le jeu survit à son lanceur")

        launcher.open()
        val games = grandchildren()
        assertEquals(1, games.size, "le lanceur suivant descend de nous, lui aussi")
        ProcessHandle.current().descendants().forEach { it.destroy() }
        games.single().onExit().get(5, TimeUnit.SECONDS)
        game.single().destroy()
        game.single().onExit().get(5, TimeUnit.SECONDS)
        assertFalse(launcher.isPlaying())
    }

    @Test
    @DisabledOnOs(OS.WINDOWS, disabledReason = "le micro ne se règle ainsi que sur Mac")
    fun `refuses a launcher someone else opened`(@TempDir dir: Path) {
        val updated = Files.createDirectories(dir.resolve("launcher")).resolve("launcher")
        // Un interpréteur, et non `sleep` : selon le système, celui-ci refuse de changer de nom.
        Files.copy(Path.of("/bin/sh").toRealPath(), updated, StandardCopyOption.COPY_ATTRIBUTES)
        val program = fakeProgram(dir)
        val other = ProcessBuilder(updated.toString(), "-c", "read attente").start()
        try {
            val launcher = OfficialLauncher(dir, listOf(listOf("true")), program)
            assertThrows(OfficialLauncherAlreadyOpen::class.java) { launcher.open() }
            assertFalse(launcher.isPlaying())
            OfficialLauncher(dir, listOf(listOf("true"))).refuseIfOpenElsewhere() // ailleurs que sur Mac
        } finally {
            other.destroy()
        }
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun `on windows, refuses an open launcher that does not know us yet`(@TempDir dir: Path) {
        val file = dir.resolve("launcher_profiles.json")
        Files.writeString(file, existing)
        // Un programme de Windows qui attend, sous le nom du lanceur.
        val fake = dir.resolve("MinecraftLauncher.exe")
        Files.copy(Path.of(System.getenv("SystemRoot"), "System32", "cmd.exe"), fake)
        val launcher = OfficialLauncher(dir, emptyList(), names = setOf("minecraftlauncher.exe"))
        launcher.refuseIfOpenElsewhere("1.20.1-forge-47.4.2")

        val other = ProcessBuilder(fake.toString(), "/k").start()
        try {
            assertThrows(OfficialLauncherAlreadyOpen::class.java) {
                launcher.refuseIfOpenElsewhere("1.20.1-forge-47.4.2")
            }
            launcher.writeProfile(profile(dir))
            launcher.refuseIfOpenElsewhere("1.20.1-forge-47.4.2")
            assertThrows(OfficialLauncherAlreadyOpen::class.java) {
                launcher.refuseIfOpenElsewhere("1.20.1-forge-47.5.0")
            }
        } finally {
            other.destroy()
            other.waitFor()
        }
    }

    private fun grandchildren(): List<ProcessHandle> =
        ProcessHandle.current().children().flatMap { it.children() }.toList()

    /** Un lanceur qui, comme le vrai, ouvre le jeu et reste derrière lui. */
    private fun fakeProgram(dir: Path): Path {
        val program = dir.resolve("lanceur")
        Files.writeString(program, "#!/bin/sh\nsleep 30 &\nwait\n")
        program.toFile().setExecutable(true)
        return program
    }

    @Test
    fun `writes a server list the game can read, once`(@TempDir dir: Path) {
        ServerList.ensure(dir, "Rise of Isles", "waterline:25565")
        val file = dir.resolve("servers.dat")
        val expected = "0a0000" + "090007" + "servers".hex() + "0a00000001" +
            "080004" + "name".hex() + "000d" + "Rise of Isles".hex() +
            "080002" + "ip".hex() + "000f" + "waterline:25565".hex() + "0000"
        assertEquals(expected, Files.readAllBytes(file).joinToString("") { "%02x".format(it) })

        ServerList.ensure(dir, "Autre", "ailleurs")
        assertEquals(expected.length / 2, Files.size(file).toInt())
    }

    private fun String.hex() = toByteArray().joinToString("") { "%02x".format(it) }
}

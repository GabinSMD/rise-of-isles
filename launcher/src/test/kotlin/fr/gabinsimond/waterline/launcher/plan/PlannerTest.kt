package fr.gabinsimond.waterline.launcher.plan

import fr.gabinsimond.waterline.launcher.manifest.JavaInfo
import fr.gabinsimond.waterline.launcher.manifest.MinecraftInfo
import fr.gabinsimond.waterline.launcher.manifest.ModEntry
import fr.gabinsimond.waterline.launcher.manifest.PackInfo
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.manifest.ServerInfo
import fr.gabinsimond.waterline.launcher.state.InstallState
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class PlannerTest {

    private fun mod(id: String, file: String, hash: String) =
        ModEntry(id, file, "https://waterline/files/$file", hash, 1)

    private fun manifest(vararg mods: ModEntry) = PackManifest(
        schema = 1,
        pack = PackInfo(7, "2026-08-09T14:00:00Z"),
        requiresLauncher = "0.1.0",
        minecraft = MinecraftInfo("1.20.1", "47.4.2"),
        server = ServerInfo("waterline", 25565, "Banc d'essai"),
        java = JavaInfo(17),
        mods = mods.toList(),
    )

    private val waterline = mod("waterline", "waterline.jar", "a".repeat(64))
    private val vs2 = mod("valkyrienskies", "vs2.jar", "b".repeat(64))

    @Test
    fun `a virgin install downloads everything`() {
        val actions = Planner.plan(manifest(waterline, vs2), emptyMap(), InstallState())

        assertEquals(listOf(Action.Download(waterline), Action.Download(vs2)), actions)
        assertTrue(actions.hasWork())
    }

    @Test
    fun `a conforming install does nothing`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64), "vs2.jar" to "b".repeat(64))
        val state = InstallState(7, setOf("waterline.jar", "vs2.jar"))

        val actions = Planner.plan(manifest(waterline, vs2), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Keep("vs2.jar")), actions)
        assertFalse(actions.hasWork(), "rien à faire, le jeu doit démarrer tout de suite")
    }

    @Test
    fun `a corrupt file is replaced, not kept`() {
        val onDisk = mapOf("waterline.jar" to "c".repeat(64))
        val state = InstallState(7, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(waterline), onDisk, state)

        assertEquals(listOf(Action.Replace(waterline)), actions)
    }

    @Test
    fun `a mod added to the manifest is downloaded, the others kept`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64))
        val state = InstallState(6, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(waterline, vs2), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Download(vs2)), actions)
    }

    @Test
    fun `a mod dropped from the manifest is removed when we placed it`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64), "vieux.jar" to "d".repeat(64))
        val state = InstallState(6, setOf("waterline.jar", "vieux.jar"))

        val actions = Planner.plan(manifest(waterline), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Remove("vieux.jar")), actions)
    }

    @Test
    fun `a file the player added is left alone, never removed`() {
        val onDisk = mapOf("waterline.jar" to "a".repeat(64), "minimap.jar" to "e".repeat(64))
        val state = InstallState(7, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(waterline), onDisk, state)

        assertEquals(listOf(Action.Keep("waterline.jar"), Action.Leave("minimap.jar")), actions)
        assertFalse(actions.hasWork(), "laisser un fichier tranquille n'est pas du travail")
    }

    @Test
    fun `a version bump downloads the new file and removes the old one`() {
        val newer = mod("waterline", "waterline-0.3.0.jar", "f".repeat(64))
        val onDisk = mapOf("waterline.jar" to "a".repeat(64))
        val state = InstallState(6, setOf("waterline.jar"))

        val actions = Planner.plan(manifest(newer), onDisk, state)

        assertEquals(listOf(Action.Download(newer), Action.Remove("waterline.jar")), actions)
    }

    @Test
    fun `an empty manifest with nothing on disk plans nothing`() {
        assertEquals(emptyList<Action>(), Planner.plan(manifest(), emptyMap(), InstallState()))
    }

    @Test
    fun `removals and leftovers are sorted so the plan is reproducible`() {
        val onDisk = mapOf(
            "z.jar" to "1".repeat(64), "a.jar" to "2".repeat(64),
            "m.jar" to "3".repeat(64), "b.jar" to "4".repeat(64))
        val state = InstallState(6, setOf("z.jar", "a.jar"))

        val actions = Planner.plan(manifest(), onDisk, state)

        assertEquals(
            listOf(
                Action.Remove("a.jar"), Action.Remove("z.jar"),
                Action.Leave("b.jar"), Action.Leave("m.jar")),
            actions)
    }

    @Test
    fun `a file we own but that vanished from disk is not removed twice`() {
        val state = InstallState(6, setOf("disparu.jar"))
        val actions = Planner.plan(manifest(), emptyMap(), state)
        assertEquals(emptyList<Action>(), actions)
    }

    @Test
    fun `digest comparison ignores case`() {
        val onDisk = mapOf("waterline.jar" to "A".repeat(64))
        val actions = Planner.plan(manifest(waterline), onDisk, InstallState(7, setOf("waterline.jar")))
        assertEquals(listOf(Action.Keep("waterline.jar")), actions)
    }
}

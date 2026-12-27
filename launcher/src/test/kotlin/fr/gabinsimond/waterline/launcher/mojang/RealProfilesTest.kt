package fr.gabinsimond.waterline.launcher.mojang

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue

/**
 * Les vrais fichiers, pas des fixtures.
 *
 * `vanilla-1.20.1.json` vient de `piston-meta.mojang.com`, `forge-1.20.1-47.4.2.json` a été
 * produit par l'installeur officiel de Forge exécuté sur cette machine. Un modèle qui lit
 * proprement ses propres exemples ne prouve rien ; celui-ci doit encaisser 88 bibliothèques,
 * des règles imbriquées et la forme hybride des arguments telle qu'elle est réellement publiée.
 */
class RealProfilesTest {

    private fun load(name: String): VersionProfile =
        VersionProfileReader.read(
            javaClass.getResourceAsStream("/profiles/$name")!!.readBytes())

    private val vanilla = load("vanilla-1.20.1.json")
    private val forge = load("forge-1.20.1-47.4.2.json")

    private val mac = Platform(Os.MACOS, "aarch64")
    private val windows = Platform(Os.WINDOWS, "x86_64")
    private val linux = Platform(Os.LINUX, "x86_64")

    @Test
    fun `reads the real vanilla profile`() {
        assertEquals("1.20.1", vanilla.id)
        assertEquals("net.minecraft.client.main.Main", vanilla.mainClass)
        assertEquals(88, vanilla.libraries.size)
        assertEquals("5", vanilla.assetIndex!!.id)
        assertEquals(23028853L, vanilla.downloads!!.client!!.size)
    }

    @Test
    fun `reads the real forge profile`() {
        assertEquals("1.20.1-forge-47.4.2", forge.id)
        assertEquals("1.20.1", forge.inheritsFrom)
        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", forge.mainClass)
        assertEquals(29, forge.libraries.size)
    }

    @Test
    fun `platform filtering actually removes libraries`() {
        val onMac = vanilla.librariesFor(mac).size
        val onWindows = vanilla.librariesFor(windows).size
        val onLinux = vanilla.librariesFor(linux).size

        assertTrue(onMac < 88, "des bibliothèques sont propres à d'autres systèmes")
        assertTrue(onWindows < 88)
        assertTrue(onLinux < 88)
        assertTrue(onMac > 40, "il doit rester l'essentiel : $onMac bibliothèques")
    }

    @Test
    fun `the objc bridge is macos only`() {
        fun has(platform: Platform) =
            vanilla.librariesFor(platform).any { it.name.contains("java-objc-bridge") }

        assertTrue(has(mac))
        assertFalse(has(windows))
        assertFalse(has(linux))
    }

    @Test
    fun `real jvm arguments flatten and differ across platforms`() {
        val onMac = vanilla.flattenJvmArgs(mac)
        val onWindows = vanilla.flattenJvmArgs(windows)

        assertTrue(onMac.contains("-XstartOnFirstThread"),
            "macOS exige ce drapeau, sans quoi LWJGL ne démarre pas")
        assertFalse(onWindows.contains("-XstartOnFirstThread"))
        assertTrue(onWindows.any { it.contains("HeapDumpPath") })
    }

    @Test
    fun `natives are declared as ordinary libraries, not through classifiers`() {
        // Depuis 1.19 le bloc « classifiers » a disparu. Chercher les natives là est un bug qui
        // ne rend rien et ne dit rien : le répertoire reste vide et LWJGL échoue bien plus tard.
        assertEquals(0, vanilla.libraries.count { it.downloads?.classifiers?.isNotEmpty() == true })
        assertTrue(vanilla.libraries.any { it.name.contains(":natives-") })
    }

    @Test
    fun `an intel mac gets the intel natives, one per module`() {
        val natives = vanilla.nativesFor(Platform(Os.MACOS, "x86_64"))

        assertTrue(natives.isNotEmpty(), "aucune native retenue : le jeu ne démarrerait pas")
        assertTrue(natives.all { it.name.endsWith(":natives-macos") },
            "retenues : ${natives.map { it.name }}")
        assertFalse(natives.any { it.name.contains("arm64") },
            "sur un Mac Intel, les binaires ARM ne doivent pas être déballés")

        // Un seul artefact par module : deux écraseraient les binaires l'un de l'autre.
        val modules = natives.map { it.name.substringBeforeLast(':') }
        assertEquals(modules.size, modules.toSet().size, "doublon de module : $modules")
    }

    @Test
    fun `an arm mac gets the arm natives`() {
        val natives = vanilla.nativesFor(Platform(Os.MACOS, "aarch64"))
        assertTrue(natives.isNotEmpty())
        assertTrue(natives.all { it.name.endsWith(":natives-macos-arm64") })
    }

    @Test
    fun `every supported platform gets natives`() {
        for (platform in listOf(
            Platform(Os.MACOS, "x86_64"), Platform(Os.MACOS, "aarch64"),
            Platform(Os.WINDOWS, "x86_64"), Platform(Os.LINUX, "x86_64"),
        )) {
            assertTrue(vanilla.nativesFor(platform).isNotEmpty(),
                "aucune native pour $platform : le jeu ne démarrerait pas là-bas")
        }
    }

    @Test
    fun `rules alone cannot separate the two mac architectures`() {
        // La raison d'être de nativesClassifier : Mojang donne les mêmes règles aux deux.
        val allowedOnMac = vanilla.librariesFor(mac).filter { it.name.contains(":natives-") }
        assertTrue(allowedOnMac.any { it.name.endsWith("natives-macos") })
        assertTrue(allowedOnMac.any { it.name.endsWith("natives-macos-arm64") },
            "les règles laissent passer les deux : c'est au launcher de choisir")
    }

    @Test
    fun `merging the real profiles produces something launchable`() {
        val merged = ProfileMerger.merge(vanilla, forge)

        assertEquals("1.20.1-forge-47.4.2", merged.id)
        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", merged.mainClass)
        assertEquals(117, merged.libraries.size, "29 de Forge plus 88 de vanilla")
        assertEquals("5", merged.assetIndex!!.id)
        assertNotNull(merged.downloads!!.client)

        // Forge d'abord : il remplace des classes vanilla et doit gagner sur le classpath.
        assertTrue(merged.libraries.first().name.startsWith("net.minecraftforge") ||
            merged.libraries.first().name.startsWith("cpw.mods"),
            "première bibliothèque : ${merged.libraries.first().name}")

        val gameArgs = merged.flattenGameArgs(mac)
        assertTrue(gameArgs.contains("--launchTarget"), "l'argument de Forge doit survivre")
        assertTrue(gameArgs.contains("\${auth_player_name}"), "celui de vanilla aussi")
    }

    @Test
    fun `the merged jvm arguments carry both sides`() {
        val args = ProfileMerger.merge(vanilla, forge).flattenJvmArgs(mac)

        assertTrue(args.contains("-XstartOnFirstThread"), "venu de vanilla")
        assertTrue(args.any { it.startsWith("-DignoreList=") }, "venu de Forge")
        assertTrue(args.any { it.contains("\${classpath_separator}") || it.contains("\${library_directory}") },
            "Forge introduit ses propres paramètres, que L3 devra fournir")
    }
}

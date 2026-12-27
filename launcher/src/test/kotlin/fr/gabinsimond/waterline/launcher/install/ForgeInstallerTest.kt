package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir

/**
 * Ces tests ne lancent pas le vrai installeur — c'est 6 Mo à télécharger puis plusieurs minutes
 * de rustinage. Ils prouvent ce qui est prouvable sans lui : l'URL, le fichier que l'installeur
 * exige, et la détection d'une installation déjà faite.
 */
class ForgeInstallerTest {

    private fun installer(root: Path) = ForgeInstaller(root, Downloader())

    @Test
    fun `builds the official installer url`() {
        assertEquals(
            "https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.2/" +
                "forge-1.20.1-47.4.2-installer.jar",
            installer(Path.of(".")).installerUrl("1.20.1", "47.4.2"))
    }

    @Test
    fun `writes the launcher profiles file the installer demands`(@TempDir root: Path) {
        installer(root).ensureLauncherProfiles()
        val file = root.resolve("launcher_profiles.json")
        assertTrue(Files.isRegularFile(file), "sans ce fichier l'installeur s'arrête")
        assertTrue(Files.readString(file).contains("profiles"))
    }

    @Test
    fun `does not overwrite an existing launcher profiles file`(@TempDir root: Path) {
        val file = root.resolve("launcher_profiles.json")
        Files.writeString(file, """{"profiles":{"mien":{}}}""")
        installer(root).ensureLauncherProfiles()
        assertTrue(Files.readString(file).contains("mien"))
    }

    @Test
    fun `detects an installation already in place`(@TempDir root: Path) {
        val forge = installer(root)
        assertFalse(forge.isInstalled("1.20.1", "47.4.2"))

        val profile = root.resolve("versions/1.20.1-forge-47.4.2/1.20.1-forge-47.4.2.json")
        Files.createDirectories(profile.parent)
        Files.writeString(profile, "{}")

        assertTrue(forge.isInstalled("1.20.1", "47.4.2"),
            "réinstaller Forge coûte plusieurs minutes, il faut savoir s'en dispenser")
    }
}

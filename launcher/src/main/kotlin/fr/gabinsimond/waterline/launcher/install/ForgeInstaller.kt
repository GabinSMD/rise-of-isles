package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Pose Forge en exécutant son installeur officiel, sans interface.
 *
 * Depuis 1.17, installer Forge ne consiste plus à déposer des fichiers : l'installeur exécute
 * une chaîne de processeurs — jarsplitter, binarypatcher, ForgeAutoRenamingTool — qui rustine le
 * jar vanilla classe par classe. Reproduire cela demanderait des semaines et casserait à chaque
 * version de Forge. On délègue, et on ne garde que l'orchestration.
 *
 * Le piège de l'installation sans interface tient en une ligne : **l'installeur exige un
 * `launcher_profiles.json` dans le répertoire cible**, même vide, et s'arrête sinon. Vérifié en
 * l'exécutant.
 */
class ForgeInstaller(
    private val root: Path,
    private val downloader: Downloader,
    /** Où garder l'installeur. La fenêtre le range chez elle, pas dans le Minecraft du joueur. */
    private val installersDir: Path = root.resolve("installers"),
) {

    fun installerUrl(minecraft: String, forge: String): String {
        val version = "$minecraft-$forge"
        return "https://maven.minecraftforge.net/net/minecraftforge/forge/$version/" +
            "forge-$version-installer.jar"
    }

    fun profilePath(minecraft: String, forge: String): Path {
        val id = "$minecraft-forge-$forge"
        return root.resolve("versions/$id/$id.json")
    }

    fun isInstalled(minecraft: String, forge: String): Boolean =
        Files.isRegularFile(profilePath(minecraft, forge))

    /** L'installeur refuse de travailler sans ce fichier ; on ne l'écrase jamais s'il existe. */
    fun ensureLauncherProfiles() {
        val file = root.resolve("launcher_profiles.json")
        if (Files.exists(file)) {
            return
        }
        Files.createDirectories(root)
        Files.writeString(
            file,
            """{"profiles":{},"selectedProfile":"","clientToken":"",""" +
                """"authenticationDatabase":{},"launcherVersion":{"name":"","format":21}}""")
    }

    /** @param again repose Forge même si son profil est là : une pose interrompue le laisse aussi. */
    fun install(minecraft: String, forge: String, javaBin: Path, again: Boolean = false): Path {
        if (!again && isInstalled(minecraft, forge)) {
            return profilePath(minecraft, forge)
        }
        ensureLauncherProfiles()

        val installer = installersDir.resolve("forge-$minecraft-$forge-installer.jar")
        downloader.download(installerUrl(minecraft, forge), installer)

        val process = ProcessBuilder(
            javaBin.toString(), "-jar", installer.toString(),
            "--installClient", root.toString())
            .directory(installersDir.toFile()) // l'installeur y laisse son journal
            .redirectErrorStream(true)
            .start()

        val output = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(20, TimeUnit.MINUTES)) {
            process.destroyForcibly()
            throw DownloadException("l'installeur Forge n'a pas rendu la main en 20 minutes")
        }
        if (process.exitValue() != 0) {
            throw DownloadException(
                "l'installeur Forge a échoué (code ${process.exitValue()}) :\n" +
                    output.lines().takeLast(20).joinToString("\n"))
        }
        if (!isInstalled(minecraft, forge)) {
            throw DownloadException(
                "l'installeur Forge s'est terminé sans écrire ${profilePath(minecraft, forge)}")
        }
        return profilePath(minecraft, forge)
    }
}

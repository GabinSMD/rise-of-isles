package fr.gabinsimond.waterline.launcher.launch

import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.install.DiskFull
import fr.gabinsimond.waterline.launcher.install.ForgeInstaller
import fr.gabinsimond.waterline.launcher.install.JavaRuntimeLocator
import fr.gabinsimond.waterline.launcher.install.MojangInstaller
import fr.gabinsimond.waterline.launcher.manifest.PackManifest
import fr.gabinsimond.waterline.launcher.microsoft.Session
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.mojang.ProfileMerger
import fr.gabinsimond.waterline.launcher.mojang.VersionProfile
import fr.gabinsimond.waterline.launcher.mojang.VersionProfileReader
import fr.gabinsimond.waterline.launcher.mojang.flattenGameArgs
import fr.gabinsimond.waterline.launcher.mojang.flattenJvmArgs
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.state.Settings
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Le jeu complet, posé dans notre dossier et démarré par nous : aucun autre lanceur à ouvrir.
 *
 * Il descend de ce programme-ci, ce qui lui garde le micro sur Mac.
 *
 * @param root où vont Minecraft et Forge. À part de [gameDir], qui tient les mods et les réglages.
 */
class DirectGame(
    private val root: Path,
    private val gameDir: Path,
    private val downloader: Downloader,
    private val platform: Platform = Platform.current(),
) {

    private val mojang = MojangInstaller(root, downloader, platform)
    private val forge = ForgeInstaller(root, downloader)

    /** Où le jeu écrit ce qu'il raconte, pour comprendre un arrêt. */
    val output: Path = gameDir.resolve("logs/lancement.log")

    /** Pose ou répare tout : ce qui est déjà conforme n'est pas retéléchargé. */
    fun install(manifest: PackManifest, onStep: (String, Int, Int) -> Unit) {
        val minecraft = manifest.minecraft.version
        onStep("Minecraft $minecraft", 0, 0)
        if (!Files.exists(clientJar(minecraft))) checkRoom()
        val vanillaFile = root.resolve("versions/$minecraft/$minecraft.json")
        val url = mojang.resolveProfileUrl(minecraft)
        // Mojang glisse l'empreinte SHA-1 du profil dans son adresse.
        downloader.download(url, vanillaFile, expectedSha1 = Regex("/([0-9a-f]{40})/").find(url)?.groupValues?.get(1))
        val vanilla = read(vanillaFile)
        mojang.installClient(vanilla)
        mojang.installLibraries(vanilla)
        mojang.installNatives(vanilla)
        mojang.installAssets(vanilla) { done, total -> onStep("Images et sons", done, total) }

        onStep("Forge, une à trois minutes", 0, 0)
        val forgeFile = forge.install(
            minecraft, manifest.minecraft.forge, JavaRuntimeLocator.locate(manifest.java.major), again = true)
        val modded = read(forgeFile)
        mojang.installLibraries(modded)
        // Forge écarte du chemin le jar qui porte le nom de sa version : c'est lui qu'il attend là.
        Files.copy(clientJar(minecraft), clientJar(modded.id), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun checkRoom() {
        Files.createDirectories(root)
        val free = Files.getFileStore(root).usableSpace
        if (free < ROOM) throw DiskFull(ROOM - free)
    }

    /**
     * Le jeton de la session y figure : ne jamais écrire cette commande dans un journal.
     *
     * @param house l'adresse de la capitainerie, si la session est la sienne et non celle de Mojang
     */
    fun command(manifest: PackManifest, session: Session, settings: Settings, house: String? = null): List<String> {
        val minecraft = manifest.minecraft.version
        val profile = ProfileMerger.merge(
            read(root.resolve("versions/$minecraft/$minecraft.json")),
            read(forge.profilePath(minecraft, manifest.minecraft.forge)))

        val memory = settings.memory?.let { "${it}G" }
        val java = memory?.let { manifest.java.args.withMemory(it) } ?: manifest.java.args
        val server = if (settings.joinServer) {
            listOf("--quickPlayMultiplayer", "${manifest.server.host}:${manifest.server.port}")
        } else {
            emptyList()
        }
        return LaunchCommand.build(
            JavaRuntimeLocator.locate(manifest.java.major).toString(),
            LaunchProfile(
                profile.mainClass, emptyList(),
                java + house?.let { HouseSignIn.javaArgs(root, it) }.orEmpty() + profile.flattenJvmArgs(platform),
                profile.flattenGameArgs(platform) + server),
            values(profile, session), File.pathSeparator)
    }

    fun start(manifest: PackManifest, session: Session, settings: Settings, house: String? = null): Process {
        Files.createDirectories(output.parent)
        house?.let { HouseSignIn.install(root, downloader) }
        return ProcessBuilder(command(manifest, session, settings, house))
            .directory(gameDir.toFile())
            .redirectErrorStream(true)
            .redirectOutput(output.toFile())
            .start()
    }

    private fun values(profile: VersionProfile, session: Session) = mapOf(
        "auth_player_name" to session.name,
        "auth_uuid" to session.id.toString().replace("-", ""),
        "auth_access_token" to session.token,
        "auth_xuid" to "",
        "clientid" to "",
        "user_type" to "msa",
        "version_name" to profile.id,
        "version_type" to "release",
        "game_directory" to gameDir.toString(),
        "assets_root" to root.resolve("assets").toString(),
        "assets_index_name" to (profile.assetIndex?.id ?: profile.assets.orEmpty()),
        "natives_directory" to root.resolve("natives/${profile.id}").toString(),
        "library_directory" to root.resolve("libraries").toString(),
        "classpath_separator" to File.pathSeparator,
        "classpath" to classpath(profile).joinToString(File.pathSeparator),
        "launcher_name" to "rise-of-isles",
        "launcher_version" to LauncherVersion.CURRENT.toString())

    private fun classpath(profile: VersionProfile): List<Path> =
        mojang.libraryPaths(profile) + listOf(clientJar(profile.id))

    private fun clientJar(version: String) = root.resolve("versions/$version/$version.jar")

    private fun read(file: Path): VersionProfile =
        if (Files.isRegularFile(file)) VersionProfileReader.read(Files.readAllBytes(file))
        else throw DownloadException("il manque $file")

    private companion object {
        /** Le jeu posé pèse 850 Mo ; Forge a besoin de place pour travailler. */
        const val ROOM = 1_500_000_000L
    }
}

/** Le jeu s'est arrêté tout seul. [lastWords] : la fin de son journal. */
class GameCrashed(val code: Int, lastWords: String) :
    Exception("le jeu s'est arrêté (code $code)\n$lastWords")

/** Les dernières lignes d'un journal, sans jamais en lire plus que nécessaire. */
fun tail(file: Path, lines: Int = 40): String = try {
    Files.newBufferedReader(file).useLines { all ->
        val kept = ArrayDeque<String>()
        for (line in all) {
            if (kept.size == lines) kept.removeFirst()
            kept.addLast(line)
        }
        kept.joinToString("\n")
    }
} catch (e: java.io.IOException) {
    ""
}

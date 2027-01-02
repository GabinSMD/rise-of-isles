package fr.gabinsimond.waterline.launcher.update

import fr.gabinsimond.waterline.launcher.LauncherVersion
import fr.gabinsimond.waterline.launcher.manifest.LauncherRelease
import fr.gabinsimond.waterline.launcher.mojang.Os
import fr.gabinsimond.waterline.launcher.net.Downloader
import fr.gabinsimond.waterline.launcher.verify.Digest
import fr.gabinsimond.waterline.launcher.verify.ManifestSignature
import fr.gabinsimond.waterline.launcher.verify.PublicKey
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Un launcher plus récent que celui qui tourne, pour cette machine. */
class Newer internal constructor(
    val version: LauncherVersion,
    val url: String,
    val sha256: String,
    val size: Long,
    /** Où il est, ou sera une fois téléchargé. */
    val jar: Path,
    internal val manifest: ByteArray,
    internal val signature: ByteArray,
)

/**
 * La mise à jour du launcher par lui-même.
 *
 * L'application installée n'est jamais modifiée : Windows verrouille un programme ouvert, et macOS
 * redemanderait le micro. La nouvelle version est posée à côté, dans le dossier du jeu, et c'est elle
 * que l'application ouvre. Abîmée ou incapable de s'ouvrir, elle est ignorée : l'application
 * d'origine reste toujours là pour aller chercher la suivante.
 *
 * Elle est annoncée par le manifeste du pack et couverte par la même signature, vérifiée à chaque
 * ouverture et non au seul téléchargement.
 */
class LauncherUpdate(
    private val dir: Path,
    private val current: LauncherVersion,
    private val target: String = targetOfThisMachine(),
    private val downloader: Downloader = Downloader(),
    private val publicKey: ByteArray = PublicKey.embedded(),
) {
    private val manifestFile = dir.resolve("manifest.json")
    private val signatureFile = dir.resolve("manifest.json.sig")

    /** La version déjà posée, si elle est intacte et plus récente. */
    fun installed(): Newer? {
        val newer = runCatching {
            read(Files.readAllBytes(manifestFile), Files.readAllBytes(signatureFile))
        }.getOrNull() ?: return null
        val intact = runCatching {
            Files.size(newer.jar) == newer.size && Digest.sha256(newer.jar) == newer.sha256
        }.getOrDefault(false)
        return newer.takeIf { intact }
    }

    /** Ce que le serveur propose de plus récent. Une panne de réseau remonte à l'appelant. */
    fun offered(manifestUrl: String): Newer? = read(downloader.fetch(manifestUrl), downloader.fetch("$manifestUrl.sig"))

    /** Télécharge, vérifie, puis seulement retient cette version. */
    fun install(newer: Newer, progress: (Long) -> Unit = {}) {
        downloader.download(newer.url, newer.jar, expectedSha256 = newer.sha256, progress = progress)
        // Coupé entre les deux, la signature ne correspond plus : rien n'est posé, et l'on recommencera.
        Files.write(signatureFile, newer.signature)
        Files.write(manifestFile, newer.manifest)
        forgetOthers(newer.jar)
    }

    /** À dire juste avant d'ouvrir une version. Sans [confirm] derrière, deux fois, elle est écartée. */
    fun trying(newer: Newer) {
        Files.createDirectories(dir)
        Files.writeString(tries(dir), "${newer.sha256} ${failures(newer.sha256) + 1} ${newer.version}")
    }

    private fun read(manifest: ByteArray, signature: ByteArray): Newer? {
        if (!ManifestSignature.verify(manifest, signature, publicKey)) return null
        // Rien d'autre n'est lu : un pack d'un format à venir doit encore pouvoir nous mettre à jour.
        val release = json.decodeFromString(Announcement.serializer(), String(manifest, Charsets.UTF_8))
            .launcher?.checked() ?: return null
        val version = LauncherVersion.parse(release.version)
        val file = release.files[target] ?: return null
        if (version <= current || failures(file.sha256) >= MOST_TRIES) return null
        return Newer(
            version, file.url, file.sha256, file.size, dir.resolve("launcher-$version-${file.sha256.take(8)}.jar"),
            manifest, signature)
    }

    private fun failures(sha256: String): Int = runCatching {
        val (tried, count) = Files.readString(tries(dir)).trim().split(' ')
        if (tried == sha256) count.toInt() else 0
    }.getOrDefault(0)

    /** Sous Windows, la version qui tourne est verrouillée : elle partira la fois suivante. */
    private fun forgetOthers(kept: Path) = Files.list(dir).use { files ->
        files.filter { it != kept && it.fileName.toString().matches(OWN_JAR) }
            .forEach { runCatching { Files.delete(it) } }
    }

    @Serializable
    private class Announcement(val launcher: LauncherRelease? = null)

    companion object {
        private const val MOST_TRIES = 2
        private val OWN_JAR = Regex("""launcher-\d+\.\d+\.\d+-[0-9a-f]{8}\.jar""")
        private val json = Json { ignoreUnknownKeys = true }

        private fun tries(dir: Path) = dir.resolve("essais")

        /** La fenêtre de cette version tient : elle est bonne. Une autre, écartée avant elle, reste suspecte. */
        fun confirm(dir: Path, version: LauncherVersion) {
            val file = tries(dir)
            if (Files.exists(file) && Files.readString(file).trim().endsWith(" $version")) Files.delete(file)
        }

        /** Le nom que `-Pcible` donne au jar de cette machine. */
        fun targetOfThisMachine(
            os: Os = Os.current(), arch: String = System.getProperty("os.arch"),
        ) = os.name.lowercase() + if (arch == "aarch64" || arch == "arm64") "-arm64" else "-x64"
    }
}

package fr.gabinsimond.waterline.launcher.install

import fr.gabinsimond.waterline.launcher.mojang.AssetIndexReader
import fr.gabinsimond.waterline.launcher.mojang.Platform
import fr.gabinsimond.waterline.launcher.mojang.VersionProfile
import fr.gabinsimond.waterline.launcher.mojang.VersionProfileReader
import fr.gabinsimond.waterline.launcher.mojang.librariesFor
import fr.gabinsimond.waterline.launcher.mojang.nativesFor
import fr.gabinsimond.waterline.launcher.mojang.relativePath
import fr.gabinsimond.waterline.launcher.mojang.url
import fr.gabinsimond.waterline.launcher.net.DownloadException
import fr.gabinsimond.waterline.launcher.net.Downloader
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pose tout ce que Mojang fournit : le profil, le jar client, les bibliothèques, les natives et
 * les assets.
 *
 * L'installeur de Forge ne s'occupe d'aucun de ces éléments sauf le jar client — c'est vérifié,
 * pas supposé. Sans cette classe, il manquerait 88 bibliothèques et environ 500 Mo de
 * ressources, et le jeu s'arrêterait au premier écran.
 */
class MojangInstaller(
    private val root: Path,
    private val downloader: Downloader,
    private val platform: Platform,
    /** Hôte des ressources. Détourné dans les tests pour rester hors réseau. */
    private val resourcesBase: String = fr.gabinsimond.waterline.launcher.mojang.RESOURCES_BASE,
) {

    companion object {
        const val VERSION_MANIFEST =
            "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json"
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Résout l'URL du profil d'une version depuis le manifeste public de Mojang. */
    fun resolveProfileUrl(versionId: String): String {
        val manifest = json.parseToJsonElement(String(downloader.fetch(VERSION_MANIFEST)))
        val entry = manifest.jsonObject["versions"]!!.jsonArray
            .firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.content == versionId }
            ?: throw DownloadException("version $versionId absente du manifeste Mojang")
        return entry.jsonObject["url"]!!.jsonPrimitive.content
    }

    fun readProfile(url: String): VersionProfile =
        VersionProfileReader.read(downloader.fetch(url))

    fun installClient(profile: VersionProfile) {
        val client = profile.downloads?.client ?: return
        downloader.download(
            client.url,
            root.resolve("versions/${profile.id}/${profile.id}.jar"),
            expectedSha1 = client.sha1.ifBlank { null })
    }

    /** Pose les bibliothèques autorisées ici et rend le classpath, dans l'ordre du profil. */
    fun installLibraries(profile: VersionProfile): List<Path> =
        profile.librariesFor(platform).mapNotNull { library ->
            val artifact = library.downloads?.artifact ?: return@mapNotNull null
            val target = root.resolve("libraries").resolve(artifact.path)
            downloader.download(artifact.url, target, expectedSha1 = artifact.sha1.ifBlank { null })
            target
        }

    /**
     * Pose et déballe les natives — les bibliothèques compilées propres au système, que la JVM
     * charge depuis un répertoire et non depuis le classpath.
     */
    fun installNatives(profile: VersionProfile): Path {
        val nativesDir = root.resolve("natives/${profile.id}")
        Files.createDirectories(nativesDir)

        for (library in profile.nativesFor(platform)) {
            val artifact = library.downloads?.artifact ?: continue
            val archive = root.resolve("libraries").resolve(artifact.path)
            downloader.download(
                artifact.url, archive, expectedSha1 = artifact.sha1.ifBlank { null })
            Unzip.nativesInto(archive, nativesDir)
        }
        return nativesDir
    }

    fun installAssets(profile: VersionProfile, onProgress: (Int, Int) -> Unit = { _, _ -> }) {
        val ref = profile.assetIndex ?: return

        val indexFile = root.resolve("assets/indexes/${ref.id}.json")
        downloader.download(ref.url, indexFile, expectedSha1 = ref.sha1.ifBlank { null })

        val index = AssetIndexReader.read(Files.readAllBytes(indexFile))
        val total = index.objects.size
        var done = 0
        for (obj in index.objects.values) {
            downloader.download(
                obj.url(resourcesBase),
                root.resolve("assets/objects").resolve(obj.relativePath()),
                expectedSha1 = obj.hash)
            done++
            onProgress(done, total)
        }
    }
}

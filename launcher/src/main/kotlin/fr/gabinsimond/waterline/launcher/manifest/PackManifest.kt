package fr.gabinsimond.waterline.launcher.manifest

import fr.gabinsimond.waterline.launcher.LauncherVersion
import kotlinx.serialization.Serializable

private val HEX_64 = Regex("[0-9a-f]{64}")

/**
 * La dernière version du launcher, que les launchers installés vont chercher seuls.
 *
 * @param files un jar par cible, nommée comme `-Pcible` : `macos-x64`, `windows-x64`…
 */
@Serializable
data class LauncherRelease(
    val version: String,
    val files: Map<String, LauncherFile>,
) {
    /** Lui-même, une fois sûr que tout y est bien formé. */
    fun checked(): LauncherRelease {
        try {
            LauncherVersion.parse(version)
        } catch (e: IllegalArgumentException) {
            throw ManifestException("version du launcher illisible : ${e.message}")
        }
        for ((target, file) in files) {
            if (!file.url.startsWith("https://")) {
                throw ManifestException("l'URL du launcher « $target » doit être en https")
            }
            if (!HEX_64.matches(file.sha256) || file.size < 0) {
                throw ManifestException("empreinte ou taille invalide pour le launcher « $target »")
            }
        }
        return this
    }
}

@Serializable
data class LauncherFile(
    val url: String,
    val sha256: String,
    val size: Long,
)

/** Contrat entre le serveur et le launcher. Voir la spec §5. */
@Serializable
data class PackManifest(
    val schema: Int,
    val pack: PackInfo,
    val requiresLauncher: String,
    val minecraft: MinecraftInfo,
    val server: ServerInfo,
    val java: JavaInfo,
    val mods: List<ModEntry>,
    val links: Links = Links(),
    val launcher: LauncherRelease? = null,
) {
    /** Le pack d'un joueur : sans les mods d'ambiance, s'il n'en veut pas. */
    fun with(extras: Boolean): PackManifest = if (extras) this else copy(mods = mods.filterNot { it.extra })
}

/**
 * Les autres outils que la fenêtre consulte. Tout est facultatif : ce qui n'est pas en ligne
 * n'est pas annoncé, et la fenêtre s'en passe.
 *
 * @param harbour adresse de la capitainerie, sans barre finale
 * @param pages pages du site affichées en onglets. Elles sont faites une fois, sur le site.
 */
@Serializable
data class Links(
    val harbour: String? = null,
    val pages: List<SitePage> = emptyList(),
)

@Serializable
data class SitePage(
    val title: String,
    val url: String,
)

@Serializable
data class PackInfo(
    val version: Int,
    val published: String,
    val notes: String = "",
)

@Serializable
data class MinecraftInfo(
    val version: String,
    val forge: String,
)

/** @param houseAccounts vrai quand le serveur demande à la capitainerie, et non plus à Mojang, qui entre. */
@Serializable
data class ServerInfo(
    val host: String,
    val port: Int,
    val name: String,
    val houseAccounts: Boolean = false,
)

@Serializable
data class JavaInfo(
    val major: Int,
    val args: List<String> = emptyList(),
)

/**
 * Un fichier à poser dans `mods/`.
 *
 * @param file nom de fichier nu — jamais un chemin. C'est vérifié à la lecture : un manifeste
 *             compromis pourrait autrement écrire n'importe où sur le disque.
 * @param sha256 empreinte en minuscules, normalisée à la lecture
 * @param extra  vrai pour un mod d'ambiance, côté joueur seulement, dont on peut se passer
 */
@Serializable
data class ModEntry(
    val id: String,
    val file: String,
    val url: String,
    val sha256: String,
    val size: Long,
    val extra: Boolean = false,
)

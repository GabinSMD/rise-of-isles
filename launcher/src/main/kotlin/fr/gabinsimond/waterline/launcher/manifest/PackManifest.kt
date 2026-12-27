package fr.gabinsimond.waterline.launcher.manifest

import kotlinx.serialization.Serializable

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
)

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

@Serializable
data class ServerInfo(
    val host: String,
    val port: Int,
    val name: String,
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
 */
@Serializable
data class ModEntry(
    val id: String,
    val file: String,
    val url: String,
    val sha256: String,
    val size: Long,
)

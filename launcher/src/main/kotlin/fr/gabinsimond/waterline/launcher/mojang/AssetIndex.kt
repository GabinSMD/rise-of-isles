package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AssetObject(val hash: String, val size: Long)

@Serializable
data class AssetIndex(val objects: Map<String, AssetObject> = emptyMap())

/**
 * Chemin d'un objet dans `assets/objects`.
 *
 * Mojang range ses ressources par empreinte, réparties dans 256 sous-répertoires nommés d'après
 * les deux premiers caractères. Le nom logique — `icons/icon_16x16.png` — ne sert qu'à l'index :
 * sur le disque, seul le hachage compte.
 */
fun AssetObject.relativePath(): String {
    require(hash.length >= 2) { "empreinte d'objet trop courte : « $hash »" }
    return "${hash.take(2)}/$hash"
}

/** Hôte des ressources de Mojang. Injectable pour que les tests restent hors réseau. */
const val RESOURCES_BASE = "https://resources.download.minecraft.net"

fun AssetObject.url(base: String = RESOURCES_BASE): String = "$base/${relativePath()}"

object AssetIndexReader {
    private val json = Json { ignoreUnknownKeys = true }
    fun read(bytes: ByteArray): AssetIndex =
        json.decodeFromString(AssetIndex.serializer(), String(bytes, Charsets.UTF_8))
}

package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class Download(
    val url: String,
    val sha1: String = "",
    val size: Long = 0,
    val path: String = "",
)

@Serializable
data class LibraryDownloads(
    val artifact: Download? = null,
    val classifiers: Map<String, Download> = emptyMap(),
)

@Serializable
data class Library(
    val name: String,
    val downloads: LibraryDownloads? = null,
    val rules: List<Rule>? = null,
    val natives: Map<String, String> = emptyMap(),
)

@Serializable
data class AssetIndexRef(
    val id: String,
    val url: String,
    val sha1: String = "",
    val size: Long = 0,
    val totalSize: Long = 0,
)

@Serializable
data class ClientDownloads(val client: Download? = null)

/**
 * Profil de version Mojang ou Forge.
 *
 * Les arguments ne sont pas une simple liste de chaînes : chaque entrée est soit une chaîne,
 * soit un objet `{ rules, value }` où `value` est une chaîne ou un tableau. C'est cette forme
 * hybride que [flattenJvmArgs] aplatit, en écartant au passage tout ce qui dépend d'une
 * fonctionnalité que nous n'activons pas.
 */
@Serializable
data class VersionProfile(
    val id: String,
    val inheritsFrom: String? = null,
    val mainClass: String,
    val assetIndex: AssetIndexRef? = null,
    val assets: String? = null,
    val downloads: ClientDownloads? = null,
    val libraries: List<Library> = emptyList(),
    val arguments: JsonObject? = null,
)

object VersionProfileReader {

    internal val codec = Json { ignoreUnknownKeys = true }

    fun read(bytes: ByteArray): VersionProfile =
        codec.decodeFromString(VersionProfile.serializer(), String(bytes, Charsets.UTF_8))
}

fun VersionProfile.librariesFor(platform: Platform): List<Library> =
    libraries.filter { it.rules.allows(platform) }

fun VersionProfile.flattenJvmArgs(platform: Platform): List<String> =
    flattenArgs("jvm", platform)

fun VersionProfile.flattenGameArgs(platform: Platform): List<String> =
    flattenArgs("game", platform)

private fun VersionProfile.flattenArgs(key: String, platform: Platform): List<String> {
    val array = arguments?.get(key) as? JsonArray ?: return emptyList()
    val out = mutableListOf<String>()
    for (element in array) {
        when (element) {
            is JsonPrimitive -> out += element.content
            is JsonObject -> {
                val rules = element["rules"]?.let {
                    VersionProfileReader.codec.decodeFromJsonElement(
                        ListSerializer(Rule.serializer()), it)
                }
                if (rules.allows(platform)) {
                    out += element["value"].asStrings()
                }
            }
            else -> Unit
        }
    }
    return out
}

private fun JsonElement?.asStrings(): List<String> = when (this) {
    null -> emptyList()
    is JsonPrimitive -> listOf(content)
    is JsonArray -> map { it.jsonPrimitive.content }
    else -> emptyList()
}

/**
 * Bibliothèques natives à déballer sur cette machine.
 *
 * Elles ne sont pas signalées par un champ dédié : depuis 1.19, Mojang a abandonné le bloc
 * `classifiers` et les publie comme des bibliothèques ordinaires dont le nom porte un
 * classifieur `natives-*`. Les repérer par l'ancien champ ne rend rien — silencieusement.
 */
fun VersionProfile.nativesFor(platform: Platform): List<Library> {
    val wanted = ":" + platform.nativesClassifier()
    return librariesFor(platform).filter { it.name.endsWith(wanted) }
}

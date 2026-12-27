package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Combine un profil enfant à son parent, selon `inheritsFrom`.
 *
 * Forge ne publie pas un profil complet : il déclare hériter de `1.20.1` et ne décrit que ses
 * différences — sa classe principale, ses bibliothèques, ses arguments. Sans fusion, il manque
 * le jar client, l'index d'assets et les 88 bibliothèques vanilla.
 *
 * **L'ordre des bibliothèques n'est pas cosmétique.** Forge remplace des classes de Minecraft ;
 * si les bibliothèques vanilla passaient devant sur le classpath, la JVM chargerait les
 * originales et le jeu planterait à l'initialisation, sans rien qui désigne la cause. Les
 * bibliothèques de l'enfant passent donc en premier.
 */
object ProfileMerger {

    fun merge(parent: VersionProfile, child: VersionProfile): VersionProfile =
        child.copy(
            inheritsFrom = null,
            assetIndex = child.assetIndex ?: parent.assetIndex,
            assets = child.assets ?: parent.assets,
            downloads = child.downloads ?: parent.downloads,
            libraries = child.libraries + parent.libraries,
            arguments = mergeArguments(parent.arguments, child.arguments),
        )

    /** Concaténation parent puis enfant, clé par clé. */
    private fun mergeArguments(parent: JsonObject?, child: JsonObject?): JsonObject? {
        if (parent == null) return child
        if (child == null) return parent

        val keys = parent.keys + child.keys
        return JsonObject(keys.associateWith { key ->
            val left = (parent[key] as? JsonArray)?.toList() ?: emptyList()
            val right = (child[key] as? JsonArray)?.toList() ?: emptyList()
            JsonArray(left + right)
        })
    }
}

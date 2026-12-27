package fr.gabinsimond.waterline.launcher.mojang

import kotlinx.serialization.Serializable

enum class Os {
    WINDOWS, MACOS, LINUX;

    companion object {
        fun fromMojang(name: String): Os? = when (name) {
            "windows" -> WINDOWS
            "osx" -> MACOS
            "linux" -> LINUX
            else -> null
        }

        fun current(): Os {
            val name = System.getProperty("os.name").lowercase()
            return when {
                name.contains("win") -> WINDOWS
                name.contains("mac") || name.contains("darwin") -> MACOS
                else -> LINUX
            }
        }
    }
}

data class Platform(val os: Os, val arch: String) {

    /**
     * Classifieur des bibliothèques natives à retenir sur cette machine.
     *
     * Les règles de Mojang ne suffisent pas ici : `natives-macos` et `natives-macos-arm64`
     * portent **exactement les mêmes règles** — `os.name = osx`, sans mention d'architecture.
     * Les retenir toutes deux déballerait les binaires Intel par-dessus les ARM ou l'inverse,
     * et LWJGL échouerait au chargement avec un message qui ne désigne pas la cause. C'est donc
     * au launcher de trancher d'après le nom.
     */
    fun nativesClassifier(): String = when (os) {
        Os.WINDOWS -> when (arch) {
            "x86" -> "natives-windows-x86"
            "aarch64", "arm64" -> "natives-windows-arm64"
            else -> "natives-windows"
        }
        Os.MACOS -> when (arch) {
            "aarch64", "arm64" -> "natives-macos-arm64"
            else -> "natives-macos"
        }
        Os.LINUX -> "natives-linux"
    }

    companion object {
        fun current(): Platform = Platform(Os.current(), System.getProperty("os.arch"))
    }
}

@Serializable
data class OsRule(
    val name: String? = null,
    val arch: String? = null,
    val version: String? = null,
)

@Serializable
data class Rule(
    val action: String,
    val os: OsRule? = null,
    val features: Map<String, Boolean>? = null,
)

/**
 * Décide si une bibliothèque ou un argument s'applique à cette machine.
 *
 * Mojang publie un profil unique pour tous les systèmes et distingue par ces règles. Les évaluer
 * de travers installe les natives de Windows sur un Mac — panne spectaculaire et pourtant
 * discrète, puisque le téléchargement, lui, réussit.
 *
 * Deux points comptent. **La dernière règle qui correspond l'emporte**, ce qui permet le motif
 * courant « tout autoriser, puis interdire macOS ». Et **une règle portant sur une
 * fonctionnalité n'est jamais satisfaite** : mode démo, écran partagé, résolution personnalisée
 * sont hors périmètre, donc les arguments qui en dépendent ne doivent pas entrer dans la ligne
 * de commande.
 */
fun List<Rule>?.allows(platform: Platform): Boolean {
    if (this.isNullOrEmpty()) {
        return true
    }
    var allowed = false
    for (rule in this) {
        if (!rule.matches(platform)) {
            continue
        }
        allowed = rule.action == "allow"
    }
    return allowed
}

private fun Rule.matches(platform: Platform): Boolean {
    if (features != null && features.isNotEmpty()) {
        return false
    }
    val target = os ?: return true
    target.name?.let { if (Os.fromMojang(it) != platform.os) return false }
    target.arch?.let { if (it != platform.arch) return false }
    target.version?.let {
        if (!Regex(it).containsMatchIn(System.getProperty("os.version") ?: "")) return false
    }
    return true
}

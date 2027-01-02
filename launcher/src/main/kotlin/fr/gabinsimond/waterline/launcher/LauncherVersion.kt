package fr.gabinsimond.waterline.launcher

/**
 * Version du launcher, en trois nombres.
 *
 * Elle sert à une seule chose, mais elle est vitale : refuser d'installer un pack qui exige un
 * launcher plus récent. Sans ce garde-fou, un launcher ancien poserait une configuration qu'il
 * ne sait pas gérer et produirait une installation cassée que personne ne saurait
 * diagnostiquer.
 */
data class LauncherVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<LauncherVersion> {

    override fun compareTo(other: LauncherVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    /** Vrai si ce launcher est au moins aussi récent que ce qu'exige le manifeste. */
    fun satisfies(required: LauncherVersion): Boolean = this >= required

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        /** Version de ce binaire. À incrémenter en même temps que `launcher-ui/macos/Info.plist`. */
        val CURRENT = LauncherVersion(0, 8, 0)

        fun parse(text: String): LauncherVersion {
            val parts = text.split('.')
            require(parts.size == 3) { "version attendue sous la forme x.y.z, reçu « $text »" }
            val numbers = parts.map { part ->
                part.toIntOrNull()?.takeIf { it >= 0 }
                    ?: throw IllegalArgumentException("version invalide « $text »")
            }
            return LauncherVersion(numbers[0], numbers[1], numbers[2])
        }
    }
}

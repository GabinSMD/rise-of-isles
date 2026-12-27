package fr.gabinsimond.waterline.launcher.mojang

/**
 * Coordonnée Maven vers chemin de dépôt.
 *
 * Purement syntaxique, et pourtant la source d'erreur la plus banale d'un launcher maison : le
 * classifieur s'insère **avant** l'extension, pas après, et l'extension elle-même peut être
 * imposée par un suffixe `@zip`. Se tromper produit un fichier téléchargé au mauvais endroit,
 * donc un classpath incomplet, donc un plantage au démarrage sans rapport apparent.
 */
object MavenCoordinate {

    fun toPath(coordinate: String): String {
        val split = coordinate.split('@', limit = 2)
        val body = split[0]
        val extension = split.getOrNull(1) ?: "jar"

        val parts = body.split(':')
        require(parts.size in 3..4) { "coordonnée Maven invalide : « $coordinate »" }
        require(parts.all { it.isNotBlank() }) { "coordonnée Maven incomplète : « $coordinate »" }

        val group = parts[0]
        val artifact = parts[1]
        val version = parts[2]
        val classifier = parts.getOrNull(3)?.let { "-$it" } ?: ""

        return "${group.replace('.', '/')}/$artifact/$version/$artifact-$version$classifier.$extension"
    }
}

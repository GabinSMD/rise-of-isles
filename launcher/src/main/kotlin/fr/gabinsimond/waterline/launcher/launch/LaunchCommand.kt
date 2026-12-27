package fr.gabinsimond.waterline.launcher.launch

/**
 * Profil de lancement résolu.
 *
 * Il est fourni tel quel : le remplir à partir du profil de version Mojang et de l'installation
 * Forge est le travail de L2. Ici on ne fait que le transformer en ligne de commande, ce qui
 * rend l'opération entièrement testable sans rien télécharger.
 */
data class LaunchProfile(
    val mainClass: String,
    val classpath: List<String>,
    val jvmArgs: List<String>,
    val gameArgs: List<String>,
)

/**
 * Construit la ligne de commande du jeu, et la rend présentable dans un journal.
 *
 * Minecraft passe le jeton d'accès du joueur en argument de ligne de commande. Ce jeton vaut son
 * compte pendant vingt-quatre heures : il ne doit jamais atterrir dans un fichier de journal, ni
 * dans un rapport d'incident collé sur un salon de discussion. D'où [redact] — et le fait qu'il
 * soit testé au même titre que le reste.
 */
object LaunchCommand {

    private val PLACEHOLDER = Regex("""\$\{([A-Za-z0-9_]+)}""")

    fun build(
        javaBin: String,
        profile: LaunchProfile,
        values: Map<String, String>,
        separator: String,
    ): List<String> {
        val argv = mutableListOf(javaBin)
        argv += profile.jvmArgs.map { it.resolve(values) }
        if (profile.classpath.isNotEmpty()) {
            argv += "-cp"
            argv += profile.classpath.joinToString(separator)
        }
        argv += profile.mainClass
        argv += profile.gameArgs.map { it.resolve(values) }
        return argv
    }

    /**
     * Remplace chaque secret par des astérisques, où qu'il apparaisse — un jeton peut être collé
     * à l'intérieur d'un argument plus large, pas seulement seul.
     */
    fun redact(argv: List<String>, secrets: Collection<String>): List<String> {
        val real = secrets.filter { it.isNotBlank() }
        if (real.isEmpty()) {
            return argv
        }
        return argv.map { arg -> real.fold(arg) { acc, secret -> acc.replace(secret, "***") } }
    }

    private fun String.resolve(values: Map<String, String>): String =
        PLACEHOLDER.replace(this) { match ->
            val key = match.groupValues[1]
            values[key]
                ?: throw IllegalStateException(
                    "valeur manquante pour le paramètre « $key » de la ligne de commande")
        }
}

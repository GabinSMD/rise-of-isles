package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path

/**
 * Ce que le jeu demande à l'ordinateur, en un seul choix.
 *
 * Il se pose dans les réglages du jeu au moment où on le choisit, et plus jamais ensuite : ce que le joueur
 * retouche en jeu reste. Chaque niveau écrit les mêmes lignes, pour que l'on puisse revenir.
 *
 * Même léger, on voit à huit tronçons, 128 blocs : à six, un navire sort de la brume à portée de canon.
 *
 * @param extras vrai : avec les mods d'ambiance, ceux que le pack marque `extra`
 * @param gusts les traînées de vent de notre mod, en pour cent
 */
enum class Graphics(val label: String, val extras: Boolean, private val gusts: Int, private val options: Map<String, String>) {

    LEGER("Léger", false, 30, options(
        view = 8, entities = 5, fancy = 0, particles = 1, clouds = "false", shadows = false, blend = 1, reach = "0.75", images = 60)),
    EQUILIBRE("Équilibré", true, 100, options(
        view = 10, entities = 8, fancy = 1, particles = 0, clouds = "fast", shadows = true, blend = 2, reach = "1.0", images = 120)),
    BEAU("Beau", true, 100, options(
        view = 12, entities = 12, fancy = 1, particles = 0, clouds = "true", shadows = true, blend = 2, reach = "1.0", images = 120));

    fun write(gameDir: Path) {
        val file = file(gameDir)
        val left = options.toMutableMap()
        val lines = (if (Files.exists(file)) Files.readAllLines(file) else emptyList()).map { line ->
            val key = line.substringBefore(':')
            left.remove(key)?.let { "$key:$it" } ?: line
        }
        Files.createDirectories(gameDir)
        Files.write(file, lines + left.map { "${it.key}:${it.value}" })
        ScreenSettings.put(gameDir, "trainees_de_vent", gusts.toString())
    }

    companion object {

        /** Sans rien savoir de la carte graphique, la mémoire et le processeur disent assez l'âge de la machine. */
        fun advised(memory: Int, processors: Int): Graphics = if (memory <= 8 || processors <= 4) LEGER else EQUILIBRE

        /** En gigaoctets. Le jeu léger tient dans deux, mesuré ; trois lui laissent de l'aise quand la machine les a. */
        fun memory(machine: Int): Int = if (machine <= 6) 2 else 3

        /** Le jeu a-t-il déjà ses réglages ? Ils sont alors au joueur. */
        fun isSet(gameDir: Path): Boolean = Files.exists(file(gameDir))

        private fun file(gameDir: Path) = gameDir.resolve("options.txt")
    }
}

private fun options(
    view: Int, entities: Int, fancy: Int, particles: Int, clouds: String, shadows: Boolean, blend: Int, reach: String, images: Int,
) = mapOf(
    "renderDistance" to "$view", "simulationDistance" to "$entities", "graphicsMode" to "$fancy",
    "particles" to "$particles", "renderClouds" to "\"$clouds\"", "entityShadows" to "$shadows",
    "biomeBlendRadius" to "$blend", "entityDistanceScaling" to reach, "maxFps" to "$images")

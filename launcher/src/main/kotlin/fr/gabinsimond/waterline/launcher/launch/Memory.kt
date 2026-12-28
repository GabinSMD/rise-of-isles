package fr.gabinsimond.waterline.launcher.launch

/** Remplace la mémoire maximale parmi des arguments Java, par exemple par « 6G ». */
fun List<String>.withMemory(memory: String): List<String> =
    listOf("-Xmx$memory") + filterNot { it.startsWith("-Xmx") || it.startsWith("-Xms") }

/** La mémoire maximale que demandent ces arguments, en gigaoctets entiers. */
fun List<String>.memoryGigabytes(): Int? {
    val asked = firstNotNullOfOrNull { Regex("-Xmx(\\d+)([gGmM])").matchEntire(it) } ?: return null
    val (amount, unit) = asked.destructured
    return if (unit.lowercase() == "g") amount.toInt() else amount.toInt() / 1024
}

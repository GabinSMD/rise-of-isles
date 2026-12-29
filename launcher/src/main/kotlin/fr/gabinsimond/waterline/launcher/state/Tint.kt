package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path

/**
 * La couleur des écrans, la même que dans le jeu : `Tint` et `Palette` de `mc.client.dress`, à changer ensemble.
 *
 * Le choix vit dans le réglage du jeu, pas dans le nôtre : changé en jeu, il se voit ici, et l'inverse.
 */
enum class Tint(val label: String, val ground: Int, val patch: Int) {
    GOUDRON("Noir goudron", 0x151311, 0x35302C),
    BORDEAUX("Bordeaux", 0x2C0D12, 0x7E2230),
    RHUM("Rhum", 0x2A190C, 0x8A5423),
    VERT("Vert profond", 0x101F19, 0x2F6B50);

    companion object {
        private const val FILE = "config/waterline-client.toml"
        private val SECTION = Regex("""(?m)^[ \t]*\[affichage][ \t]*$""")
        private val CHOICE = Regex("""(?m)^([ \t]*couleur[ \t]*=[ \t]*)"([^"\r\n]*)"""")

        /** La couleur de départ tant que le joueur n'a rien choisi. */
        fun read(gameDir: Path): Tint = runCatching {
            val name = CHOICE.find(Files.readString(gameDir.resolve(FILE)))?.groupValues?.get(2)
            values().find { it.name.equals(name, ignoreCase = true) }
        }.getOrNull() ?: GOUDRON

        /** Ne change que cette ligne : le reste du fichier est au jeu, qui complète ce qui manque. */
        fun write(gameDir: Path, tint: Tint) {
            val file = gameDir.resolve(FILE)
            val before = if (Files.exists(file)) Files.readString(file) else ""
            val line = "couleur = \"${tint.name}\""
            val after = when {
                CHOICE.containsMatchIn(before) -> CHOICE.replaceFirst(before, "$1\"${tint.name}\"")
                SECTION.containsMatchIn(before) -> SECTION.replaceFirst(before, "[affichage]\n\t$line")
                else -> before + (if (before.isEmpty() || before.endsWith("\n")) "" else "\n") + "[affichage]\n\t$line\n"
            }
            Files.createDirectories(file.parent)
            Files.writeString(file, after)
        }
    }
}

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

    /** Son nom pour le site et la capitainerie. */
    val key get() = name.lowercase()

    companion object {
        private val CHOICE = Regex("""(?m)^[ \t]*couleur[ \t]*=[ \t]*"([^"\r\n]*)"""")

        /** La couleur de départ tant que le joueur n'a rien choisi. */
        fun read(gameDir: Path): Tint = runCatching {
            val name = CHOICE.find(Files.readString(ScreenSettings.file(gameDir)))?.groupValues?.get(1)
            values().find { it.name.equals(name, ignoreCase = true) }
        }.getOrNull() ?: GOUDRON

        fun of(key: String?): Tint? = values().find { it.key == key }

        fun write(gameDir: Path, tint: Tint) = ScreenSettings.put(gameDir, "couleur", "\"${tint.name}\"")
    }
}

package fr.gabinsimond.waterline.launcher.state

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TintTest {

    @Test
    fun `the colour is the one of the game, both ways`(@TempDir dir: Path) {
        assertEquals(Tint.GOUDRON, Tint.read(dir), "avant la première partie")
        Tint.write(dir, Tint.RHUM)
        assertEquals(Tint.RHUM, Tint.read(dir))

        val file = dir.resolve("config/waterline-client.toml")
        val game = "\n[son]\n\tmer = true\n\n[affichage]\n\t#La couleur des écrans.\n\t#Allowed Values: GOUDRON, BORDEAUX\n\tcouleur = \"%s\"\n\tautre = 3\n"
        Files.writeString(file, game.format("BORDEAUX"))
        assertEquals(Tint.BORDEAUX, Tint.read(dir))
        Tint.write(dir, Tint.VERT)
        assertEquals(game.format("VERT"), Files.readString(file), "rien d'autre ne bouge")

        Files.writeString(file, "[affichage]\n\tautre = 3\n")
        Tint.write(dir, Tint.VERT)
        assertEquals("[affichage]\n\tcouleur = \"VERT\"\n\tautre = 3\n", Files.readString(file))
        Files.writeString(file, "couleur = \"MAUVE\"")
        assertEquals(Tint.GOUDRON, Tint.read(dir))
    }
}

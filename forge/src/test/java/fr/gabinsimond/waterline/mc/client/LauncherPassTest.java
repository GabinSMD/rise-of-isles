package fr.gabinsimond.waterline.mc.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class LauncherPassTest {

    private static final String SECRET = "a".repeat(64);

    @Test
    void lePasseNePartQueVersSonServeur() {
        List<String> file = List.of("jeu.exemple.fr:25565", SECRET);
        assertEquals(SECRET, LauncherPass.secretFor("jeu.exemple.fr", file));
        assertEquals(SECRET, LauncherPass.secretFor("jeu.exemple.fr:25565", file));
        assertNull(LauncherPass.secretFor("jeu.exemple.fr:25566", file));
        assertNull(LauncherPass.secretFor("pirate.exemple.fr", file));
    }

    @Test
    void unFichierAbimeNeDonneRien() {
        assertNull(LauncherPass.secretFor("jeu.exemple.fr", List.of()));
        assertNull(LauncherPass.secretFor("jeu.exemple.fr", List.of("jeu.exemple.fr", "autre chose")));
    }
}

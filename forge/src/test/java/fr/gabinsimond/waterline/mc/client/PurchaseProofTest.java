package fr.gabinsimond.waterline.mc.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class PurchaseProofTest {

    private static final String SECRET = "a".repeat(64);

    @Test
    void laPreuveVaALaCapitainerieDuFichier() {
        PurchaseProof.Request request = PurchaseProof.read(List.of("https://capitainerie.exemple.fr/", SECRET));
        assertEquals("https://capitainerie.exemple.fr/v1/preuve", request.address().toString());
        assertEquals(SECRET, request.secret());
    }

    @Test
    void unFichierAbimeNEnvoieRien() {
        assertNull(PurchaseProof.read(List.of()));
        assertNull(PurchaseProof.read(List.of("https://capitainerie.exemple.fr", "autre chose")));
        assertNull(PurchaseProof.read(List.of("file:///etc/passwd", SECRET)));
        assertNull(PurchaseProof.read(List.of("https://[", SECRET)));
        assertNull(PurchaseProof.read(List.of("http://capitainerie.exemple.fr", SECRET)), "jamais en clair");
        assertNull(PurchaseProof.read(List.of("http://127.0.0.1:x@exemple.fr", SECRET)));
    }

    /** La capitainerie calcule la même : voir {@code annonce} dans capitainerie/src/maison.js. */
    @Test
    void mojangNeVoitQuUneEmpreinte() {
        assertEquals("ffe054fe7ae0cb6dc65c3af9b61d5209f439851d", PurchaseProof.announced(SECRET));
    }
}

package fr.gabinsimond.waterline.launcher.ui

import fr.gabinsimond.waterline.launcher.server.Act
import fr.gabinsimond.waterline.launcher.server.Captain
import fr.gabinsimond.waterline.launcher.server.Deed
import fr.gabinsimond.waterline.launcher.server.Rank
import fr.gabinsimond.waterline.launcher.server.Repute
import fr.gabinsimond.waterline.launcher.server.Secret
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LogbookTest {

    @Test
    fun `numbers read as on the site`() {
        assertEquals(listOf("50 min", "2 h", "45 h 10", "2 h 05"), listOf(50L, 120, 2710, 125).map(::playtime))
        assertEquals(listOf("0 m", "1 km", "184,3 km"), listOf(0L, 1000, 184_320).map(::way))
        assertEquals(listOf("+3", "0", "−12"), listOf(3, 0, -12).map(::signed))
    }

    @Test
    fun `what the game does not tell is not shown as zero`() {
        assertEquals(emptyList<Any>(), figures(Captain("Morvan")))
        assertEquals(listOf("1" to "navire perdu"), figures(Captain("Morvan", prive = Secret(perdus = 1))))
    }

    companion object {
        /** Une fiche bien remplie, comme la capitainerie la rend. */
        val MORVAN = Captain(
            "Morvan", "Les Tenaces", "capitaine", 17, Rank(2, "Bosco", 860, 1200), "Corsaire",
            listOf(
                Deed("Pirates vaincus", 12), Deed("Navires coulés", 5), Deed("Monstre marin vaincu", 1),
                Deed("Trésors trouvés", 4), Deed("Îles prises", 3), Deed("Ventes de marchandises", 21)),
            Secret(2710, 184_320, 2, 3, Repute(34, listOf(Act("Pirate vaincu", 10), Act("Marchand pillé", -12), Act("Contrat honoré", 3)))))
    }
}

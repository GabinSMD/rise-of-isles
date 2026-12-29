package fr.gabinsimond.waterline.core.crew;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.gabinsimond.waterline.core.crew.DeckWalk.Cell;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeckWalkTest {

    /** Vue en coupe, étage par étage, du bas vers le haut : {@code #} plein, {@code .} vide, {@code H} échelle. */
    private static DeckWalk.Deck deck(String[]... floors) {
        return new DeckWalk.Deck() {
            private char at(Cell c) {
                return c.y() < 0 || c.y() >= floors.length || c.z() < 0 || c.z() >= floors[c.y()].length
                    || c.x() < 0 || c.x() >= floors[c.y()][c.z()].length() ? '.' : floors[c.y()][c.z()].charAt(c.x());
            }

            @Override
            public boolean open(Cell c) {
                return at(c) != '#';
            }

            @Override
            public boolean floor(Cell c) {
                return at(c) == '#';
            }

            @Override
            public boolean climbable(Cell c) {
                return at(c) == 'H';
            }
        };
    }

    @Test
    void walksAroundAWall() {
        DeckWalk.Deck deck = deck(new String[] {"#####", "#####", "#####"}, new String[] {"..#..", "..#..", "....."},
            new String[] {"..#..", "..#..", "....."});
        List<Cell> path = DeckWalk.path(deck, new Cell(0, 1, 0), new Cell(4, 1, 0), 0);
        assertEquals(8, path.size());
        assertEquals(new Cell(4, 1, 0), path.get(7));
    }

    @Test
    void climbsAStepButNotAWall() {
        DeckWalk.Deck step = deck(new String[] {"###"}, new String[] {"..#"});
        assertEquals(new Cell(2, 2, 0), DeckWalk.path(step, new Cell(0, 1, 0), new Cell(2, 2, 0), 0).get(1));
        DeckWalk.Deck wall = deck(new String[] {"###"}, new String[] {"..#"}, new String[] {"..#"});
        assertNull(DeckWalk.path(wall, new Cell(0, 1, 0), new Cell(2, 3, 0), 1));
    }

    @Test
    void takesTheLadderDownToTheHold() {
        DeckWalk.Deck hold = deck(new String[] {"####"}, new String[] {"H..."}, new String[] {"H..."}, new String[] {"H..."},
            new String[] {"H###"}, new String[] {"...."}, new String[] {"...."});
        List<Cell> path = DeckWalk.path(hold, new Cell(3, 5, 0), new Cell(3, 1, 0), 0);
        assertNotNull(path);
        assertEquals(new Cell(3, 1, 0), path.get(path.size() - 1));
        assertTrue(path.contains(new Cell(0, 3, 0)));
        assertNotNull(DeckWalk.path(hold, new Cell(3, 1, 0), new Cell(3, 5, 0), 0));
    }

    @Test
    void stopsAtArmsLength() {
        DeckWalk.Deck deck = deck(new String[] {"######"}, new String[] {"....##"}, new String[] {"....##"},
            new String[] {"....##"});
        List<Cell> path = DeckWalk.path(deck, new Cell(0, 1, 0), new Cell(5, 1, 0), 3);
        assertEquals(new Cell(3, 1, 0), path.get(path.size() - 1));
        assertEquals(List.of(), DeckWalk.path(deck, new Cell(3, 1, 0), new Cell(3, 1, 0), 0));
    }

    @Test
    void findsAFootingNearby() {
        DeckWalk.Deck deck = deck(new String[] {"###"}, new String[] {"#.."}, new String[] {"#.."});
        assertEquals(new Cell(1, 1, 0), DeckWalk.footing(deck, new Cell(0, 1, 0), 2));
        assertNull(DeckWalk.footing(deck, new Cell(20, 1, 0), 2));
    }
}

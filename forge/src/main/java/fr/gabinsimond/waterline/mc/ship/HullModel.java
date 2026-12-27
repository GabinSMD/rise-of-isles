package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.Compartment;
import fr.gabinsimond.waterline.core.HullGrid;
import java.util.List;

/**
 * Géométrie navale résolue : la grille et ses compartiments.
 *
 * <p>Immuable et publié d'un coup. Le thread physique compare {@code generation} à celle
 * qu'il a déjà traitée pour savoir s'il doit réconcilier l'eau — c'est moins fragile que de
 * comparer des références, et ça se lit dans un journal.
 */
public record HullModel(HullGrid grid, List<Compartment> compartments, long generation) {

    public HullModel {
        compartments = List.copyOf(compartments);
    }
}

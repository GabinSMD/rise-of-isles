package fr.gabinsimond.waterline.core;

import java.util.List;

/**
 * L'état du gréement à un instant donné, figé.
 *
 * <p>La surface déployée est calculée une fois, à la construction. Le thread physique passe
 * soixante fois par seconde et n'a aucune raison de reparcourir une liste pour retrouver un
 * nombre qui n'a pas bougé.
 *
 * <p>L'objet est immuable et se publie d'un thread à l'autre par une simple référence
 * {@code volatile} — c'est la seule traversée de thread autorisée par la spec, et elle suffit
 * parce qu'on ne modifie jamais un instantané : on en fabrique un neuf.
 *
 * @param panels       les toiles, dans un ordre sans signification
 * @param deployedArea surface effective totale, en m²
 * @param generation   numéro d'ordre du balayage qui l'a produit
 * @param bow          le sens de l'étrave, donné par la barre
 * @param cargo        masse des caisses à bord, en kg
 */
public record Rig(List<SailPanel> panels, double deployedArea, long generation, Bow bow, double cargo) {

    /** Un navire sans une once de toile. */
    public static final Rig BARE = new Rig(List.of(), 0.0, 0L, Bow.NORTH, 0.0);

    public Rig {
        panels = List.copyOf(panels);
    }

    public static Rig of(List<SailPanel> panels, long generation) {
        return of(panels, generation, Bow.NORTH);
    }

    public static Rig of(List<SailPanel> panels, long generation, Bow bow) {
        return of(panels, generation, bow, 0.0);
    }

    public static Rig of(List<SailPanel> panels, long generation, Bow bow, double cargo) {
        double area = 0.0;
        for (SailPanel panel : panels) {
            area += panel.effectiveArea();
        }
        return new Rig(panels, area, generation, bow, cargo);
    }

    /** La part de la voilure qui porte, de 0 à 1 : affalée ou déchirée, elle n'y compte plus. */
    public double spread() {
        double whole = 0.0;
        for (SailPanel panel : panels) {
            whole += panel.area() * panel.materialCoefficient();
        }
        return whole <= 0.0 ? 0.0 : deployedArea / whole;
    }

    public int hoistedCount() {
        int count = 0;
        for (SailPanel panel : panels) {
            if (panel.hoisted()) {
                count++;
            }
        }
        return count;
    }
}

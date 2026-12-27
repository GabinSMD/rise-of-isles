package fr.gabinsimond.waterline.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Forme persistable de l'eau embarquée.
 *
 * <p>Un compartiment n'a pas d'identité : il naît d'un flood-fill et son rang change au
 * moindre recalcul. Ce qui a une identité, c'est son <em>point bas</em> — le voxel le plus
 * bas, départagé par x puis z. Il ne bouge pas tant que le fond de la cale ne bouge pas, et
 * quand il bouge, la géométrie a de toute façon changé assez pour qu'une réconciliation soit
 * due.
 *
 * <p>C'est donc par lui qu'on sauvegarde, jamais par un index. Une entrée orpheline — la
 * cale a été détruite entre deux sauvegardes — est ignorée : l'eau qui n'a plus de
 * compartiment n'existe plus.
 */
public final class WaterLedger {

    private WaterLedger() {}

    /** Volume d'eau d'un compartiment, désigné par son point bas. */
    public record Entry(int sumpX, int sumpY, int sumpZ, double volume) {}

    public static List<Entry> capture(List<Compartment> compartments, double[] water) {
        if (water.length != compartments.size()) {
            throw new IllegalArgumentException("un volume d'eau par compartiment est attendu");
        }
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < compartments.size(); i++) {
            if (water[i] <= 0) {
                continue; // une cale sèche n'a rien à dire
            }
            Compartment c = compartments.get(i);
            entries.add(new Entry(c.sumpX(), c.sumpY(), c.sumpZ(), water[i]));
        }
        return entries;
    }

    public static double[] restore(List<Compartment> compartments, List<Entry> entries) {
        Map<Long, Double> bySump = new HashMap<>();
        for (Entry e : entries) {
            bySump.merge(key(e.sumpX(), e.sumpY(), e.sumpZ()), e.volume(), Double::sum);
        }

        double[] water = new double[compartments.size()];
        for (int i = 0; i < compartments.size(); i++) {
            Compartment c = compartments.get(i);
            Double stored = bySump.get(key(c.sumpX(), c.sumpY(), c.sumpZ()));
            if (stored != null) {
                water[i] = Math.min(stored, c.volume());
            }
        }
        return water;
    }

    /** Coordonnées de bloc empaquetées ; 21 bits par axe couvrent tout navire imaginable. */
    private static long key(int x, int y, int z) {
        return ((long) (x & 0x1FFFFF) << 42) | ((long) (y & 0x1FFFFF) << 21) | (z & 0x1FFFFF);
    }
}

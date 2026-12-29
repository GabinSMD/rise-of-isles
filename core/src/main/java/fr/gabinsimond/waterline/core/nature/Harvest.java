package fr.gabinsimond.waterline.core.nature;

import fr.gabinsimond.waterline.core.port.Harbour;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Les plantes sauvages qu'on cueille sur les îles, et ce qu'en donnent les marchands des deux ports. */
public enum Harvest {

    ANANAS("ananas", Harbour.GALET, 4),
    PIMENT("piment", Harbour.GALET, 5),
    INDIGO("indigo", Harbour.GALET, 6),
    TABAC("tabac", Harbour.BRAISE, 5),
    COCHLEAIRE("cochléaire", Harbour.BRAISE, 4);

    /** On ne vend pas une feuille : il en faut tant. */
    public static final int LOT = 8;

    private final String title;
    private final Harbour lacking;
    private final int price;

    Harvest(String title, Harbour lacking, int price) {
        this.title = title;
        this.lacking = lacking;
        this.price = price;
    }

    public String title() {
        return title;
    }

    /** Le nom de l'objet et du bloc. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Doublons le lot. Le port où la plante ne pousse pas paie plein tarif, l'autre la moitié. */
    public int price(Harbour port) {
        return port == lacking ? price : (price + 1) / 2;
    }

    /** @param taken combien de chaque plante part, toujours par lots entiers */
    public record Sale(int doubloons, Map<Harvest, Integer> taken) {}

    /**
     * Ce qu'un marchand prend de ce sac, les plus chères d'abord.
     *
     * @param purse ce qu'il veut bien dépenser encore aujourd'hui pour ce joueur
     */
    public static Sale sale(Harbour port, Map<Harvest, Integer> carried, int purse) {
        List<Harvest> dearest = Arrays.stream(values())
            .sorted(Comparator.comparingInt((Harvest one) -> -one.price(port))).toList();
        Map<Harvest, Integer> taken = new EnumMap<>(Harvest.class);
        int paid = 0;
        for (Harvest one : dearest) {
            int lots = Math.min(carried.getOrDefault(one, 0) / LOT, Math.max(0, purse - paid) / one.price(port));
            if (lots > 0) {
                taken.put(one, lots * LOT);
                paid += lots * one.price(port);
            }
        }
        return new Sale(paid, taken);
    }
}

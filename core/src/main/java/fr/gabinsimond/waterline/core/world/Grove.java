package fr.gabinsimond.waterline.core.world;

import static fr.gabinsimond.waterline.core.world.grove.Essence.*;

import fr.gabinsimond.waterline.core.world.grove.Essence;
import fr.gabinsimond.waterline.core.world.grove.Rock;
import java.util.Random;

/**
 * Ce qui pousse à un endroit, et combien. D'une île à l'autre, les mêmes arbres ne sont pas en même
 * nombre : l'une est à ses vieux chênes, l'autre à ses cyprès.
 *
 * @param trees arbres par tronçon de seize blocs
 * @param rocks rochers pour mille tronçons
 */
public record Grove(double trees, int rocks, Essence[] kinds, int[] shares) {

    private static final Grove BARE = grove(0, 0);

    /** Autour d'un mât, on bâtit : rien d'aussi grand qu'un arbre jusqu'à cette distance, puis de plus en plus. */
    private static final int CLEARING = 26;
    private static final int WOODS = 80;

    /** Ce que porte une île dont la flore est {@code null} : un îlot. */
    public static Grove at(Archipelago world, Terrain here, int x, int z) {
        if (here.port() || here.lava() || here.height() < Archipelago.SEA_LEVEL) {
            return BARE;
        }
        Zone zone = here.isle() == null ? null : here.isle().flora().zone();
        return of(world.clime(here, x, z), zone);
    }

    /** La part des arbres qui pousse encore à cette distance du mât. */
    public static double wildness(Terrain here, int x, int z) {
        if (here.isle() == null) {
            return 1;
        }
        PortSite port = here.isle().port();
        return Archipelago.smooth(CLEARING, WOODS, Archipelago.length(x - port.flagX(), z - port.flagZ()));
    }

    /** Ce qui pousse encore dans une clairière, en part de ce que porte un bosquet : une jungle ne s'ouvre pas autant. */
    public double thickness(double stand) {
        double open = trees >= 4 ? 0.3 : 0.12;
        return open + (1.75 - open) * stand;
    }

    /**
     * L'essence tirée ici, selon les préférences de l'île.
     *
     * @param family le tirage du bosquet : une essence y domine
     */
    public Essence draw(Isle isle, long family, Random random) {
        int chief = kinds.length == 0 ? 0 : (int) ((family >>> 20 & 0xFFFF) % kinds.length);
        double[] weights = new double[kinds.length];
        double total = 0;
        for (int i = 0; i < kinds.length; i++) {
            long taste = Noise.mix((isle == null ? 0 : isle.salt()) * 0x9E3779B97F4A7C15L + kinds[i].ordinal());
            total += weights[i] = shares[i] * (0.35 + 1.3 * (taste >>> 40 & 1023) / 1023.0) * (i == chief ? 4 : 1);
        }
        double pick = random.nextDouble() * total;
        int i = 0;
        while (i < kinds.length - 1 && (pick -= weights[i]) > 0) {
            i++;
        }
        return kinds[i];
    }

    /** Le rocher de cette île. */
    public static Rock rock(Isle isle, Random random) {
        if (isle == null || random.nextInt(100) < 85) {
            return Rock.BLOC;
        }
        return switch (isle.kind()) {
            case VOLCAN, CALDEIRA -> Rock.ORGUES;
            case DESERT -> random.nextBoolean() ? Rock.CHEMINEE : Rock.ARCHE;
            case FALAISES, AIGUILLES, LANDES, MONTAGNE, JUNGLE -> isle.flora().baked() ? Rock.CHEMINEE : Rock.ARCHE;
            default -> isle.flora().baked() ? Rock.CHEMINEE : Rock.BLOC;
        };
    }

    static Grove of(Clime clime, Zone zone) {
        return switch (clime) {
            case RIVAGE -> zone == Zone.CHAUD ? grove(3, 40, COCOTIER, 8, PALMETTE, 3, BOIS_FLOTTE, 2)
                : zone == Zone.TEMPERE ? grove(0.35, 40, PIN_PARASOL, 2, BOIS_FLOTTE, 3, BUISSON, 2)
                : grove(0.15, 60, BOIS_FLOTTE, 1);
            case RIVAGE_ROCHEUX -> grove(0.4, 160, PIN_TORDU, 3, BOIS_FLOTTE, 2, BUISSON, 2);
            case RIVAGE_ENNEIGE -> grove(0.15, 60, BOIS_FLOTTE, 1);

            case JUNGLE -> grove(7, 60, FROMAGER, 3, BOIS_DE_JUNGLE, 9, PALMETTE, 4, BUISSON, 7, TRONC_COUCHE, 1);
            case JUNGLE_CLAIRE -> grove(3, 60, COCOTIER, 5, BOIS_DE_JUNGLE, 4, FROMAGER, 1, PALMETTE, 4, BUISSON, 4);
            case BAMBOUS -> grove(1.2, 30, FROMAGER, 1, PALMETTE, 2, BUISSON, 3);
            case SAVANE -> grove(0.8, 50, PARASOL, 6, BAOBAB, 2, BUISSON, 3, ARBRE_MORT, 1);
            case PLATEAU_DE_SAVANE -> grove(0.9, 70, PARASOL, 4, BAOBAB, 3, DRAGONNIER, 2, BUISSON, 3);
            case SAVANE_VENTEUSE -> grove(0.9, 110, DRAGONNIER, 4, PARASOL, 3, BUISSON, 3, ARBRE_MORT, 1);
            case MANGROVE -> grove(0.5, 0, SAULE, 1, PALMETTE, 3);
            case DESERT -> grove(0.22, 90, ARBRE_MORT, 3, DRAGONNIER, 2, PALMETTE, 2);
            case MESA -> grove(0.2, 140, ARBRE_MORT, 3, DRAGONNIER, 1);
            case MESA_ERODEE -> grove(0.2, 220, ARBRE_MORT, 3, DRAGONNIER, 1);
            case MESA_BOISEE -> grove(2.2, 110, PIN_PARASOL, 5, DRAGONNIER, 3, BUISSON, 4, ARBRE_MORT, 1);

            case FORET -> grove(4.5, 60, CHENE, 9, VIEUX_CHENE, 2, BOULEAU, 3, CYPRES, 1, BUISSON, 5, TRONC_COUCHE, 1);
            case PRAIRIE -> grove(0.45, 50, CHENE, 4, VIEUX_CHENE, 3, CYPRES, 2, PIN_PARASOL, 2, BUISSON, 5);
            case TOURNESOLS -> grove(0.3, 40, VIEUX_CHENE, 2, CYPRES, 3, BUISSON, 4);
            case BOULEAUX -> grove(4.5, 40, BOULEAU, 10, CHENE, 2, BUISSON, 4, TRONC_COUCHE, 1);
            case VIEUX_BOULEAUX -> grove(5.5, 40, BOULEAU, 10, VIEUX_CHENE, 1, BUISSON, 3, TRONC_COUCHE, 1);
            case FLEURS -> grove(2, 40, CHENE, 4, BOULEAU, 3, CERISIER_PLEUREUR, 1, CYPRES, 2, BUISSON, 5);
            case CERISIERS -> grove(0.8, 50, CERISIER_PLEUREUR, 7, BUISSON, 3, CYPRES, 1);
            case FORET_SOMBRE -> grove(5.5, 60, CHENE_NOIR, 9, VIEUX_CHENE, 1, BUISSON, 4, TRONC_COUCHE, 2, ARBRE_MORT, 1);
            case ALPAGE -> grove(0.35, 120, SAPIN, 3, CHENE, 1, BUISSON, 4);
            case MARECAGE -> grove(2.3, 20, SAULE, 7, CYPRES, 2, ARBRE_MORT, 2, BUISSON, 4, TRONC_COUCHE, 1);
            case CHAMPIGNONS -> grove(0, 60);

            case TAIGA -> grove(6, 80, SAPIN, 10, PIN_HAUT, 4, SAPIN_GEANT, 1, BUISSON, 3, TRONC_COUCHE, 1);
            case VIEUX_EPICEAS -> grove(5, 110, SAPIN_GEANT, 6, SAPIN, 5, BUISSON, 3, TRONC_COUCHE, 2);
            case VIEUX_PINS -> grove(5, 90, PIN_HAUT, 9, SAPIN_GEANT, 2, SAPIN, 2, BUISSON, 3, TRONC_COUCHE, 2);
            case LANDES -> grove(2.6, 190, PIN_TORDU, 6, SAPIN, 4, BUISSON, 4, ARBRE_MORT, 1);
            case COLLINES_VENTEUSES -> grove(1, 220, PIN_TORDU, 6, BUISSON, 4, ARBRE_MORT, 1);
            case COLLINES_DE_GRAVIER -> grove(0.4, 260, PIN_TORDU, 3, ARBRE_MORT, 1);

            case PLAINE_ENNEIGEE -> grove(0.3, 70, SAPIN, 4, ARBRE_MORT, 1);
            case TAIGA_ENNEIGEE -> grove(5, 60, SAPIN, 10, SAPIN_GEANT, 2, PIN_HAUT, 2);
            case BOSQUET_ENNEIGE -> grove(4.5, 60, SAPIN, 10, SAPIN_GEANT, 1);
            case PICS_DE_GLACE, NEIGE -> grove(0, 60);
            case SOMMET -> grove(0.15, 90, ARBRE_MORT, 1);
            default -> BARE;
        };
    }

    private static Grove grove(double trees, int rocks, Object... table) {
        Essence[] kinds = new Essence[table.length / 2];
        int[] shares = new int[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            kinds[i] = (Essence) table[2 * i];
            shares[i] = (Integer) table[2 * i + 1];
        }
        return new Grove(trees, rocks, kinds, shares);
    }
}

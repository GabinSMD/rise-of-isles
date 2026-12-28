package fr.gabinsimond.waterline.core.world;

import static fr.gabinsimond.waterline.core.world.Clime.*;

import java.util.List;

/**
 * La végétation d'une île : ce qui pousse dans ses clairières, entre les deux, et dans ses bois. Le
 * relief est à part ({@link IsleKind}) : les deux se croisent, et une même flore donne des îles plates
 * ou montagneuses.
 */
public enum Flora {
    // De la clairière au bois, chaque végétation touche celle qui lui ressemble : on ne passe jamais
    // d'une prairie à une jungle, ni d'une lande à des bambous.

    // les terres chaudes
    BROUSSE(Zone.CHAUD, SAVANE, SAVANE, JUNGLE_CLAIRE, IsleKind.VOLCAN, IsleKind.COLLINES),
    SAVANES(Zone.CHAUD, SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE, IsleKind.FALAISES, IsleKind.PLAINE,
        IsleKind.LANDES),
    PALMES(Zone.CHAUD, JUNGLE_CLAIRE, JUNGLE_CLAIRE, JUNGLE_CLAIRE, IsleKind.ATOLL, IsleKind.PLAINE),
    JUNGLES(Zone.CHAUD, JUNGLE_CLAIRE, JUNGLE, BAMBOUS, IsleKind.JUNGLE, IsleKind.MONTAGNE, IsleKind.CALDEIRA,
        IsleKind.AIGUILLES, IsleKind.FALAISES),
    MANGROVES(Zone.CHAUD, MANGROVE, MANGROVE, MANGROVE, IsleKind.MARAIS),
    DESERTS(Zone.CHAUD, DESERT, DESERT, DESERT, IsleKind.DESERT, IsleKind.PLAINE),
    MESAS(Zone.CHAUD, MESA_ERODEE, MESA, MESA_BOISEE, IsleKind.FALAISES, IsleKind.AIGUILLES, IsleKind.LANDES),

    // les terres tempérées
    BOCAGE(Zone.TEMPERE, PRAIRIE, BOULEAUX, FORET, IsleKind.FALAISES, IsleKind.COLLINES, IsleKind.PLAINE,
        IsleKind.CALDEIRA),
    PRES(Zone.TEMPERE, TOURNESOLS, PRAIRIE, BOULEAUX, IsleKind.PLAINE, IsleKind.COLLINES, IsleKind.ATOLL),
    SOUS_BOIS(Zone.TEMPERE, PRAIRIE, FORET, FORET_SOMBRE, IsleKind.CALDEIRA, IsleKind.VOLCAN),
    OMBRES(Zone.TEMPERE, FLEURS, FORET, FORET_SOMBRE, IsleKind.AIGUILLES, IsleKind.FALAISES),
    CERISAIES(Zone.TEMPERE, PRAIRIE, FLEURS, CERISIERS, IsleKind.COLLINES, IsleKind.MONTAGNE, IsleKind.JUNGLE),
    VIEUX_BOIS(Zone.TEMPERE, BOULEAUX, VIEUX_BOULEAUX, FORET_SOMBRE, IsleKind.COLLINES, IsleKind.JUNGLE,
        IsleKind.PLAINE),
    ALPAGES(Zone.TEMPERE, ALPAGE, ALPAGE, CERISIERS, IsleKind.MONTAGNE, IsleKind.LANDES),
    MARECAGES(Zone.TEMPERE, MARECAGE, MARECAGE, MARECAGE, IsleKind.MARAIS, IsleKind.PLAINE),
    MYCELIUM(Zone.TEMPERE, CHAMPIGNONS, CHAMPIGNONS, CHAMPIGNONS, IsleKind.COLLINES, IsleKind.CALDEIRA,
        IsleKind.ATOLL),

    // les terres froides
    SAPINS(Zone.FROID, PRAIRIE, FORET, TAIGA, IsleKind.MONTAGNE, IsleKind.FALAISES),
    LANDES(Zone.FROID, Clime.LANDES, TAIGA, VIEUX_EPICEAS, IsleKind.LANDES, IsleKind.AIGUILLES),
    PINEDES(Zone.FROID, ALPAGE, TAIGA, VIEUX_PINS, IsleKind.COLLINES, IsleKind.MONTAGNE, IsleKind.JUNGLE),
    CRETES(Zone.FROID, COLLINES_DE_GRAVIER, COLLINES_VENTEUSES, Clime.LANDES, IsleKind.LANDES,
        IsleKind.MONTAGNE, IsleKind.FALAISES),

    // les glaces
    TOUNDRA(Zone.GLACE, PLAINE_ENNEIGEE, PLAINE_ENNEIGEE, TAIGA_ENNEIGEE, IsleKind.PLAINE, IsleKind.COLLINES,
        IsleKind.MONTAGNE, IsleKind.CALDEIRA, IsleKind.LANDES, IsleKind.FALAISES),
    GLACES(Zone.GLACE, PICS_DE_GLACE, PLAINE_ENNEIGEE, TAIGA_ENNEIGEE, IsleKind.PLAINE, IsleKind.FALAISES,
        IsleKind.ATOLL, IsleKind.COLLINES, IsleKind.MONTAGNE);

    private final Zone zone;
    private final Clime open;
    private final Clime between;
    private final Clime thick;
    private final List<IsleKind> kinds;

    Flora(Zone zone, Clime open, Clime between, Clime thick, IsleKind... kinds) {
        this.zone = zone;
        this.open = open;
        this.between = between;
        this.thick = thick;
        this.kinds = List.of(kinds);
    }

    public Zone zone() {
        return zone;
    }

    /** Les reliefs où elle pousse. */
    List<IsleKind> kinds() {
        return kinds;
    }

    /** @param cover 1 pour un bois, −1 pour une clairière, 0 entre les deux */
    Clime at(int cover) {
        return cover > 0 ? thick : cover < 0 ? open : between;
    }

    /** Vrai où la pierre est de la terre cuite. */
    public boolean baked() {
        return this == DESERTS || this == MESAS;
    }
}

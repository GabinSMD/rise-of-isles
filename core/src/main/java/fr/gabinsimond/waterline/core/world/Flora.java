package fr.gabinsimond.waterline.core.world;

import static fr.gabinsimond.waterline.core.world.Clime.*;

import java.util.List;

/**
 * La végétation d'une île : ce qui pousse dans ses clairières, entre les deux, et dans ses bois. Le
 * relief est à part ({@link IsleKind}) : les deux se croisent, et une même flore donne des îles plates
 * ou montagneuses.
 */
public enum Flora {
    // Celles des douze îles à conquérir. On les retrouve aussi au large.
    BRAISE(Zone.CHAUD, SAVANE, SAVANE, JUNGLE_CLAIRE, IsleKind.VOLCAN, IsleKind.COLLINES),
    BOCAGE(Zone.TEMPERE, PRAIRIE, BOULEAUX, FORET, IsleKind.FALAISES, IsleKind.COLLINES, IsleKind.PLAINE,
        IsleKind.CALDEIRA),
    SAPINS(Zone.FROID, PRAIRIE, TAIGA, FORET, IsleKind.MONTAGNE, IsleKind.FALAISES),
    CENDRES(Zone.TEMPERE, PRAIRIE, Clime.LANDES, FORET_SOMBRE, IsleKind.CALDEIRA, IsleKind.VOLCAN),
    LANDES(Zone.FROID, Clime.LANDES, TAIGA, VIEUX_EPICEAS, IsleKind.LANDES, IsleKind.AIGUILLES),
    PRES(Zone.TEMPERE, TOURNESOLS, PRAIRIE, BOULEAUX, IsleKind.PLAINE, IsleKind.COLLINES, IsleKind.ATOLL),
    PALMES(Zone.CHAUD, JUNGLE_CLAIRE, JUNGLE_CLAIRE, JUNGLE_CLAIRE, IsleKind.ATOLL, IsleKind.PLAINE),
    JUNGLES(Zone.CHAUD, BAMBOUS, JUNGLE, JUNGLE, IsleKind.JUNGLE, IsleKind.MONTAGNE, IsleKind.CALDEIRA,
        IsleKind.AIGUILLES, IsleKind.FALAISES),
    DESERTS(Zone.CHAUD, DESERT, DESERT, DESERT, IsleKind.DESERT, IsleKind.PLAINE),
    MANGROVES(Zone.CHAUD, MANGROVE, MANGROVE, MANGROVE, IsleKind.MARAIS),
    OMBRES(Zone.TEMPERE, Clime.LANDES, BAMBOUS, FORET_SOMBRE, IsleKind.AIGUILLES),
    CERISAIES(Zone.TEMPERE, PRAIRIE, FLEURS, CERISIERS, IsleKind.COLLINES, IsleKind.MONTAGNE, IsleKind.JUNGLE),

    // Le reste, au large.
    SAVANES(Zone.CHAUD, SAVANE, PLATEAU_DE_SAVANE, SAVANE_VENTEUSE, IsleKind.FALAISES, IsleKind.PLAINE,
        IsleKind.LANDES),
    MESAS(Zone.CHAUD, MESA, MESA_ERODEE, MESA_BOISEE, IsleKind.FALAISES, IsleKind.AIGUILLES, IsleKind.LANDES),
    MARECAGES(Zone.TEMPERE, MARECAGE, MARECAGE, MARECAGE, IsleKind.MARAIS),
    VIEUX_BOIS(Zone.TEMPERE, FLEURS, VIEUX_BOULEAUX, FORET_SOMBRE, IsleKind.COLLINES, IsleKind.JUNGLE,
        IsleKind.PLAINE),
    ALPAGES(Zone.TEMPERE, ALPAGE, ALPAGE, CERISIERS, IsleKind.MONTAGNE, IsleKind.LANDES),
    MYCELIUM(Zone.TEMPERE, CHAMPIGNONS, CHAMPIGNONS, CHAMPIGNONS, IsleKind.COLLINES, IsleKind.CALDEIRA,
        IsleKind.ATOLL),
    PINEDES(Zone.FROID, ALPAGE, VIEUX_PINS, TAIGA, IsleKind.COLLINES, IsleKind.MONTAGNE, IsleKind.JUNGLE),
    CRETES(Zone.FROID, COLLINES_VENTEUSES, COLLINES_DE_GRAVIER, Clime.LANDES, IsleKind.LANDES,
        IsleKind.MONTAGNE, IsleKind.FALAISES),
    TOUNDRA(Zone.GLACE, PLAINE_ENNEIGEE, PLAINE_ENNEIGEE, TAIGA_ENNEIGEE, IsleKind.PLAINE, IsleKind.COLLINES,
        IsleKind.MONTAGNE, IsleKind.CALDEIRA),
    GLACES(Zone.GLACE, PICS_DE_GLACE, PLAINE_ENNEIGEE, TAIGA_ENNEIGEE, IsleKind.PLAINE, IsleKind.FALAISES,
        IsleKind.ATOLL);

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

    /** Les reliefs où elle pousse au large. */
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

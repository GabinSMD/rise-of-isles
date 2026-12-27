package fr.gabinsimond.waterline.core.world;

/**
 * Les douze îles à conquérir, au milieu du monde. Leur nom, leur taille et leur visage ne changent jamais ; leur
 * place et le dessin de leurs côtes viennent de la graine. Aucune n'a le visage d'une autre.
 *
 * <p>Les plus grandes d'abord : c'est l'ordre dans lequel on les place, et les petites trouvent
 * toujours un trou.
 */
public enum IsleName {
    BRAISE("braise", "Port-Braise", IsleRank.GRANDE, IsleKind.VOLCAN, Flora.BRAISE),
    GALET("galet", "Fort-Galet", IsleRank.GRANDE, IsleKind.FALAISES, Flora.BOCAGE),
    VIGIE("haute-vigie", "Haute-Vigie", IsleRank.GRANDE, IsleKind.MONTAGNE, Flora.SAPINS),
    CENDRES("cendres", "Anse aux Cendres", IsleRank.MOYENNE, IsleKind.CALDEIRA, Flora.CENDRES),
    ROCHE_GRISE("roche-grise", "Roche-Grise", IsleRank.MOYENNE, IsleKind.LANDES, Flora.LANDES),
    GOELAND("goeland", "Île du Goéland", IsleRank.MOYENNE, IsleKind.PLAINE, Flora.PRES),
    PALMES("palmes", "Les Palmes", IsleRank.MOYENNE, IsleKind.ATOLL, Flora.PALMES),
    PERROQUETS("perroquets", "Île aux Perroquets", IsleRank.MOYENNE, IsleKind.JUNGLE, Flora.JUNGLES),
    SALINES("salines", "Les Salines", IsleRank.PETITE, IsleKind.DESERT, Flora.DESERTS),
    NOYES("noyes", "Bois-des-Noyés", IsleRank.PETITE, IsleKind.MARAIS, Flora.MANGROVES),
    DENT_NOIRE("dent-noire", "La Dent-Noire", IsleRank.PETITE, IsleKind.AIGUILLES, Flora.OMBRES),
    BELLE_ESCALE("belle-escale", "Belle-Escale", IsleRank.PETITE, IsleKind.COLLINES, Flora.CERISAIES);

    private final String id;
    private final String title;
    private final IsleRank rank;
    private final IsleKind kind;
    private final Flora flora;

    IsleName(String id, String title, IsleRank rank, IsleKind kind, Flora flora) {
        this.id = id;
        this.title = title;
        this.rank = rank;
        this.kind = kind;
        this.flora = flora;
    }

    public Flora flora() {
        return flora;
    }

    /** Minuscules, chiffres et tirets : le nom écrit dans les sauvegardes et les échanges. */
    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public IsleRank rank() {
        return rank;
    }

    public IsleKind kind() {
        return kind;
    }
}

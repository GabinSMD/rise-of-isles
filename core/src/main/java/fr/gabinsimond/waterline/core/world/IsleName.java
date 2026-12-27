package fr.gabinsimond.waterline.core.world;

/**
 * Les douze îles de toute saison. Leur nom, leur taille et leur visage ne changent jamais ; leur
 * place et le dessin de leurs côtes viennent de la graine. Aucune n'a le visage d'une autre.
 *
 * <p>Les plus grandes d'abord : c'est l'ordre dans lequel on les place, et les petites trouvent
 * toujours un trou.
 */
public enum IsleName {
    BRAISE("braise", "Port-Braise", IsleRank.GRANDE, IsleKind.VOLCAN),
    GALET("galet", "Fort-Galet", IsleRank.GRANDE, IsleKind.FALAISES),
    VIGIE("haute-vigie", "Haute-Vigie", IsleRank.GRANDE, IsleKind.MONTAGNE),
    CENDRES("cendres", "Anse aux Cendres", IsleRank.MOYENNE, IsleKind.CALDEIRA),
    ROCHE_GRISE("roche-grise", "Roche-Grise", IsleRank.MOYENNE, IsleKind.LANDES),
    GOELAND("goeland", "Île du Goéland", IsleRank.MOYENNE, IsleKind.PLAINE),
    PALMES("palmes", "Les Palmes", IsleRank.MOYENNE, IsleKind.ATOLL),
    PERROQUETS("perroquets", "Île aux Perroquets", IsleRank.MOYENNE, IsleKind.JUNGLE),
    SALINES("salines", "Les Salines", IsleRank.PETITE, IsleKind.DESERT),
    NOYES("noyes", "Bois-des-Noyés", IsleRank.PETITE, IsleKind.MARAIS),
    DENT_NOIRE("dent-noire", "La Dent-Noire", IsleRank.PETITE, IsleKind.AIGUILLES),
    BELLE_ESCALE("belle-escale", "Belle-Escale", IsleRank.PETITE, IsleKind.COLLINES);

    private final String id;
    private final String title;
    private final IsleRank rank;
    private final IsleKind kind;

    IsleName(String id, String title, IsleRank rank, IsleKind kind) {
        this.id = id;
        this.title = title;
        this.rank = rank;
        this.kind = kind;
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

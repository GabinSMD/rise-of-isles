package fr.gabinsimond.waterline.core.port;

import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Les gens d'un port : un métier, un prénom par port, et ce qu'ils savent du jeu. */
public enum Dweller {
    TAVERNIER("à la taverne", "Maëlle", "Gaspard",
        "Ici, on boit à tous les pavillons. Dehors, c'est une autre affaire.",
        "Mon feu ne s'éteint jamais. On le voit de la passe."),
    VIEUX_MARIN("vieux loup de mer", "Yvon", "Barnabé",
        "Un navire percé se sauve : une planche dans le trou, puis la pompe.",
        "Au nord la glace, au sud les jungles. Et plus loin, tout recommence.",
        "Une cale pleine, ça ne pardonne pas. Regardez votre ligne de flottaison."),
    MAITRE_DU_PORT("capitainerie", "Aliénor", "Corentin",
        "Pas besoin d'échelle : main vide, clic droit sur la coque, et vous êtes à bord.",
        "Le tableau du quai affiche toujours trois contrats. Rien n'expire.",
        "Amarrez-vous au ponton : vos caisses se livrent sans quitter le bord."),
    MARCHAND("au marché", "Soizic", "Anselme"),
    FORGERON("à la forge", "Brieuc", "Hermine",
        "Gargousse, boulet, main vide : voilà tout le métier de canonnier.",
        "Un canon, c'est lourd. Mettez-en autant d'un bord que de l'autre."),
    PECHEUR("à la pêche", "Loïc", "Nolwenn",
        "Par petit fond, on repêche des caisses. Le tableau paie bien l'épave.",
        "J'ai vu passer une voile ce matin. Ou c'était une mouette."),
    MATELOT("matelot", "Titouan", "Perrine",
        "Assis derrière la barre, gauche et droite suffisent.",
        "Clic droit sur la vergue pour hisser. Encore un, et la toile tombe."),
    CHARPENTIER("au chantier", "Malo", "Enora",
        "Bâtissez votre coque sans toucher le quai, posez une barre, clic droit : elle flotte.",
        "Une cloison au milieu, et une brèche ne noie que la moitié du navire."),
    CANONNIER("à la batterie", "Judicaël", "Tancrède",
        "On ne tire pas dans un port. Une fois dehors, visez la ligne de flottaison.",
        "Ces trois pièces gardent la passe. Elles n'ont jamais eu à servir.");

    private final String place;
    private final String braise;
    private final String galet;
    private final List<String> says;

    Dweller(String place, String braise, String galet, String... says) {
        this.place = place;
        this.braise = braise;
        this.galet = galet;
        this.says = List.of(says);
    }

    /** « Maëlle ». */
    public String name(Harbour harbour) {
        return harbour == Harbour.BRAISE ? braise : galet;
    }

    /** « Maëlle, à la taverne ». */
    public String title(Harbour harbour) {
        return name(harbour) + ", " + place;
    }

    /** Son allure. Port-Braise est un repaire de pirates, Fort-Galet un fort de corsaires. */
    public Attire attire(Harbour harbour) {
        boolean pirates = harbour == Harbour.BRAISE;
        return switch (this) {
            case TAVERNIER -> new Attire(Garb.TAVERNIER, pirates, pirates ? 0 : 1);
            case VIEUX_MARIN -> new Attire(pirates ? Garb.PIRATE : Garb.MATELOT, false, 3);
            case MAITRE_DU_PORT -> new Attire(pirates ? Garb.CAPITAINE : Garb.CORSAIRE, pirates, pirates ? 0 : 1);
            case MARCHAND -> new Attire(Garb.MARCHAND, pirates, pirates ? 0 : 3);
            case FORGERON -> new Attire(Garb.FORGERON, !pirates, pirates ? 1 : 0);
            case PECHEUR -> new Attire(Garb.PECHEUR, !pirates, pirates ? 0 : 2);
            case MATELOT -> new Attire(Garb.MATELOT, !pirates, pirates ? 0 : 1);
            case CHARPENTIER -> new Attire(Garb.CHARPENTIER, !pirates, pirates ? 1 : 0);
            case CANONNIER -> new Attire(pirates ? Garb.PIRATE : Garb.GARDE, false, pirates ? 1 : 0);
        };
    }

    /** Ce qu'il dit toujours ; les nouvelles du monde s'y ajoutent. */
    public List<String> says() {
        return says;
    }

    /** Le métier écrit dans une structure, « maitre-du-port ». */
    public static Optional<Dweller> byId(String id) {
        return Arrays.stream(values())
            .filter(role -> role.name().equalsIgnoreCase(id.replace('-', '_'))).findFirst();
    }
}

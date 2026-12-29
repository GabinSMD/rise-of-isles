package fr.gabinsimond.waterline.core.port;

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

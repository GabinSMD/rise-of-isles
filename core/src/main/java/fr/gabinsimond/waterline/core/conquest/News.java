package fr.gabinsimond.waterline.core.conquest;

/**
 * Une phrase à dire à tout le serveur, déjà rédigée.
 *
 * @param crew       l'équipage dont elle parle, ou 0
 * @param rendezvous l'heure où venir, en millisecondes, ou 0
 */
public record News(Kind kind, String text, int crew, long rendezvous) {

    public News(Kind kind, String text, int crew) {
        this(kind, text, crew, 0);
    }

    public enum Kind { ILE_PRISE, ILE_PERDUE, BLOCUS, BATAILLE, COURONNE, LOI, SAISON;

        /** Le nom de l'événement pour les autres outils : « ile-prise ». */
        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        }
    }
}

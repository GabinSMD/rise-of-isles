package fr.gabinsimond.waterline.core.trinket;

/** Là où un accessoire se porte : un seul à la fois. L'ordre est celui de la sauvegarde, on n'ajoute qu'à la fin. */
public enum Place {

    HEAD("Tête"),
    FACE("Visage"),
    EAR("Oreille"),
    NECK("Cou"),
    /** La droite : la gauche est pour un perroquet. */
    SHOULDER("Épaule"),
    HAND("Main"),
    BELT("Ceinture"),
    LEG("Jambe");

    private final String title;

    Place(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}

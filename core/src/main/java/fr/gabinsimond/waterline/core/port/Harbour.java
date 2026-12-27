package fr.gabinsimond.waterline.core.port;

import java.util.Optional;

/** Les deux premiers ports du monde. */
public enum Harbour {

    BRAISE("Port-Braise"),
    GALET("Fort-Galet");

    private final String title;

    Harbour(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }

    /** L'autre bout de la traversée. */
    public Harbour other() {
        return this == BRAISE ? GALET : BRAISE;
    }

    /** Le nom tapé dans une commande et écrit dans la sauvegarde. */
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Optional<Harbour> byId(String id) {
        for (Harbour harbour : values()) {
            if (harbour.id().equals(id)) {
                return Optional.of(harbour);
            }
        }
        return Optional.empty();
    }
}

package fr.gabinsimond.waterline.core.pet;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Les familiers à aptitude. Chacun sert à une chose, et aucun à se battre : choisir lequel sort est déjà un choix. */
public enum Species {

    SINGE("singe", "le singe", "du singe", "ananas", "waterline:ananas",
        "Il court ramasser ce qui traîne au sol et vous le rapporte. Le sifflet pointé sur quelqu'un l'envoie lui faire les poches.",
        "Ramasse ce qui traîne", "Ne ramasse plus rien", List.of("Filou", "Babord", "Chipeur", "Noisette", "Grippe-Sou")),
    PERROQUET("perroquet", "le perroquet", "du perroquet", "piment", "waterline:piment",
        "Il monte la garde : il crie et dit de quel côté quand un ennemi, un inconnu ou une voile approche.",
        "Monte la garde", "Tais-toi", List.of("Coco", "Vigie", "Jacasse", "Cacatois", "Rhum")),
    ERMITE("bernard-l'ermite", "le bernard-l'ermite", "du bernard-l'ermite", "poisson cru", "minecraft:cod",
        "Sur une plage, il creuse le sable et vous rapporte ce qu'il y trouve. Il ne casse aucun bloc.",
        "Fouille le sable", "Laisse le sable tranquille", List.of("Coffret", "Pince", "Bernard", "Cassette", "Tirelire"));

    /** Le nombre de robes de chaque espèce. */
    public static final int COATS = 3;

    private final String title;
    private final String the;
    private final String of;
    private final String treat;
    private final String food;
    private final String skill;
    private final String on;
    private final String off;
    private final List<String> names;

    Species(String title, String the, String of, String treat, String food, String skill, String on,
            String off, List<String> names) {
        this.title = title;
        this.the = the;
        this.of = of;
        this.treat = treat;
        this.food = food;
        this.skill = skill;
        this.on = on;
        this.off = off;
        this.names = names;
    }

    public String title() {
        return title;
    }

    /** « le singe ». */
    public String the() {
        return the;
    }

    /** « du singe ». */
    public String of() {
        return of;
    }

    /** Sa friandise, comme on la nomme. */
    public String treat() {
        return treat;
    }

    /** L'objet du jeu qui l'apprivoise. */
    public String food() {
        return food;
    }

    public String skill() {
        return skill;
    }

    /** L'ordre qui met son aptitude en marche, puis celui qui l'arrête. */
    public String order(boolean working) {
        return working ? off : on;
    }

    /** Un nom pour qui vient d'être adopté. */
    public String name(int dice) {
        return names.get(Math.floorMod(dice, names.size()));
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Species> byId(String id) {
        return Arrays.stream(values()).filter(one -> one.id().equalsIgnoreCase(id)).findFirst();
    }
}

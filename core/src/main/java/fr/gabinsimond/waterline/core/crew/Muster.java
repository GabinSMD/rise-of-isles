package fr.gabinsimond.waterline.core.crew;

import fr.gabinsimond.waterline.core.folk.Attire;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/** Qui cherche à s'embarquer : un nom et un visage, tirés au sort sans redonner un nom déjà pris. */
public final class Muster {

    private static final List<String> MEN = List.of("Yann", "Bastien", "Malo", "Ambroise", "Firmin", "Octave", "Tanguy",
        "Célestin", "Gildas", "Honoré", "Lubin", "Marcellin", "Perrin", "Isidore", "Alban", "Rémi");
    private static final List<String> WOMEN = List.of("Azénor", "Blanche", "Rozenn", "Marion", "Jeanne", "Solène",
        "Catherine", "Perrine", "Aude", "Enora", "Mathilde", "Lison");
    private static final List<String> NAMES = List.of("Tire-Bouline", "Brise-Lame", "Sans-Peur", "Mord-la-Vague",
        "Trois-Doigts", "Bras-de-Fer", "Vent-Debout", "Pied-Marin", "Sang-Salé", "Belle-Humeur", "Vieille-Corde",
        "Tête-de-Bois", "Gueule-d'Amour", "Porte-Chance", "Court-Bouillon", "Dent-de-Requin");

    private Muster() {}

    public record Recruit(String name, Duty duty, Attire attire) {

        /** « Yann Brise-Lame, gabier ». */
        public String title() {
            return name + ", " + duty.title(attire.woman());
        }
    }

    public static Recruit draw(Duty duty, Collection<String> taken, Random dice) {
        boolean woman = dice.nextInt(5) < 2;
        List<String> free = new ArrayList<>();
        for (String first : woman ? WOMEN : MEN) {
            for (String last : NAMES) {
                if (!taken.contains(first + " " + last)) {
                    free.add(first + " " + last);
                }
            }
        }
        return new Recruit(free.isEmpty() ? "Sans-Nom" : free.get(dice.nextInt(free.size())), duty,
            new Attire(duty.garb(), woman, dice.nextInt(4)));
    }
}

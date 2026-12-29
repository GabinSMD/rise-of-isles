package fr.gabinsimond.waterline.core.folk;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * L'allure d'un habitant, et le nom de son image : « corsaire_f2 ».
 *
 * @param face de 0 à {@link Garb#FACES} exclu
 */
public record Attire(Garb garb, boolean woman, int face) {

    private static final Pattern ID = Pattern.compile("([a-z]+)_([hf])(\\d)");

    public Attire {
        face = Math.floorMod(face, Garb.FACES);
    }

    public String id() {
        return garb.name().toLowerCase(Locale.ROOT) + (woman ? "_f" : "_h") + face;
    }

    public static Optional<Attire> byId(String id) {
        Matcher parts = ID.matcher(id);
        return parts.matches() ? Garb.byId(parts.group(1))
            .map(garb -> new Attire(garb, parts.group(2).equals("f"), Integer.parseInt(parts.group(3)))) : Optional.empty();
    }
}

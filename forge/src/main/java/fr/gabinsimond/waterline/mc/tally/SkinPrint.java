package fr.gabinsimond.waterline.mc.tally;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * L'empreinte du skin d'un joueur, lue dans le profil que Mojang donne au serveur à la connexion. La capitainerie en
 * fait une image : elle ne peut pas demander ce profil elle-même, Mojang le lui refuse.
 */
final class SkinPrint {

    private static final Pattern PICTURE = Pattern.compile("https?://textures\\.minecraft\\.net/texture/([0-9a-f]{20,80})");

    private SkinPrint() {}

    /** Vide pour qui garde l'apparence de base, ou si le profil est illisible : son portrait attendra. */
    static Optional<String> of(GameProfile profile) {
        for (Property property : profile.getProperties().get("textures")) {
            try {
                String json = new String(Base64.getDecoder().decode(property.getValue()), StandardCharsets.UTF_8);
                Matcher url = PICTURE.matcher(JsonParser.parseString(json).getAsJsonObject()
                    .getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString());
                if (url.matches()) {
                    return Optional.of(url.group(1));
                }
            } catch (RuntimeException e) {
                // pas de skin dans ce profil
            }
        }
        return Optional.empty();
    }
}

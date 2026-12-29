package fr.gabinsimond.waterline.mc.moderation;

import com.google.gson.JsonObject;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

/**
 * Une ligne du dossier d'un joueur.
 *
 * @param kind   {@code avertir}, {@code muet}, {@code parole}, {@code signaler}, {@code expulser},
 *               {@code bannir} ou {@code gracier}
 * @param by     qui l'a écrite, par son nom
 * @param until  la fin d'un silence en millisecondes, 0 pour toujours ou sans objet
 * @param place  où se tenait le joueur signalé, ou vide
 */
public record Entry(String id, long when, String kind, UUID player, String name, String by, String reason,
             long until, String place) {

    static Entry of(String kind, UUID player, String name, String by, String reason, long until, String place) {
        return new Entry(UUID.randomUUID().toString(), System.currentTimeMillis(), kind, player, name, by,
            reason, until, place);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putLong("when", when);
        tag.putString("kind", kind);
        tag.putUUID("player", player);
        tag.putString("name", name);
        tag.putString("by", by);
        tag.putString("reason", reason);
        tag.putLong("until", until);
        tag.putString("place", place);
        return tag;
    }

    static Entry load(CompoundTag tag) {
        return new Entry(tag.getString("id"), tag.getLong("when"), tag.getString("kind"), tag.getUUID("player"),
            tag.getString("name"), tag.getString("by"), tag.getString("reason"), tag.getLong("until"),
            tag.getString("place"));
    }

    JsonObject json() {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("quand", when);
        json.addProperty("genre", kind);
        json.addProperty("joueur", player.toString());
        json.addProperty("nom", name);
        json.addProperty("par", by);
        json.addProperty("raison", reason);
        if (until > 0) {
            json.addProperty("fin", until);
        }
        if (!place.isEmpty()) {
            json.addProperty("lieu", place);
        }
        return json;
    }
}

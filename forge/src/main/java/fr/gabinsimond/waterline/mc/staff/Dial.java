package fr.gabinsimond.waterline.mc.staff;

import fr.gabinsimond.waterline.mc.hands.HandsSettings;
import fr.gabinsimond.waterline.mc.isle.ConquestSettings;
import fr.gabinsimond.waterline.mc.sea.SeaSettings;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les réglages courants, ceux qu'on change en cours de partie. Les autres restent dans leurs fichiers. */
public enum Dial {

    SEA("Événements de mer", SeaSettings.ACTIVE),
    SOONEST("Entre deux, au plus court (min)", SeaSettings.SOONEST, 1, 240),
    LATEST("Entre deux, au plus long (min)", SeaSettings.LATEST, 1, 240),
    SHIPS("Navires sans joueur, au plus", SeaSettings.SHIPS, 0, 20),
    BATTLES("Heure des batailles", ConquestSettings.HOUR, 0, 23),
    HANDS("Marins engagés par joueur", HandsSettings.MOST, 0, 12),
    PROTECTION("Îles tenues protégées", ConquestSettings.PROTECTED),
    GUESTS("Liste blanche", server -> server.getPlayerList().isUsingWhitelist() ? 1 : 0);

    public final String label;
    /** Vrai pour un oui ou non. */
    public final boolean toggle;
    private final int least;
    private final int most;
    private final ToIntFunction<MinecraftServer> now;
    private final IntConsumer write;

    Dial(String label, BooleanValue value) {
        this(label, true, 0, 1, server -> value.get() ? 1 : 0, asked -> {
            value.set(asked == 1);
            value.save();
        });
    }

    /** @param least les mêmes bornes que dans le fichier */
    Dial(String label, IntValue value, int least, int most) {
        this(label, false, least, most, server -> value.get(), asked -> {
            value.set(asked);
            value.save();
        });
    }

    /** La liste blanche est à Minecraft : {@link #set} s'en charge. */
    Dial(String label, ToIntFunction<MinecraftServer> now) {
        this(label, true, 0, 1, now, asked -> {});
    }

    Dial(String label, boolean toggle, int least, int most, ToIntFunction<MinecraftServer> now, IntConsumer write) {
        this.label = label;
        this.toggle = toggle;
        this.least = least;
        this.most = most;
        this.now = now;
        this.write = write;
    }

    int now(MinecraftServer server) {
        return now.applyAsInt(server);
    }

    /** Écrit la valeur, ramenée dans ses bornes, et la rend. */
    int set(MinecraftServer server, int asked) {
        int value = Mth.clamp(asked, least, most);
        if (this == GUESTS) {
            // Comme /whitelist : ceux qui sont déjà là restent, sauf si enforce-whitelist le veut autrement.
            server.getPlayerList().setUsingWhiteList(value == 1);
            server.kickUnlistedPlayers(server.createCommandSourceStack());
        } else {
            write.accept(value);
        }
        return value;
    }

    public String say(int value) {
        return toggle ? value == 1 ? "oui" : "non" : String.valueOf(value);
    }
}

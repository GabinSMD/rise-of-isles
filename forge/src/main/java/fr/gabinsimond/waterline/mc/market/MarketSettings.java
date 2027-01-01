package fr.gabinsimond.waterline.mc.market;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les marchés des îles, dans {@code serverconfig/waterline-marches.toml}. Relu à chaud. */
public final class MarketSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("marche");

    static final IntValue PRICE = value("prix", 100, 0, 100_000, "Doublons pour bâtir un marché sur une île que l'on tient.");
    static final IntValue TRUCE = value("treve", 12, 0, 64,
        "Autour d'un marché ouvert, les joueurs ne se blessent pas, jusqu'à tant de blocs. Rien ne protège en mer. À 0, jamais.");

    static {
        B.pop().push("equipage");
    }

    static final IntValue SHARE = value("part", 5, 0, 50,
        "Ce que touche l'équipage de l'île sur les affaires des autres, en pour cent.");
    static final IntValue DAILY = value("parJour", 100, 0, 100_000,
        "Le plus qu'un équipage touche ainsi en un jour, toutes ses îles réunies : un empire ne rapporte pas plus.");

    static {
        B.pop().push("marchand");
    }

    static final IntValue CRAVING = value("envie", 130, 100, 500,
        "Ce que paie le marchand pour ce dont son île a envie, en pour cent du prix habituel.");
    static final IntValue CRAVING_TIME = value("minutesParEnvie", 90, 0, 10_080, "Durée d'une envie. À 0, il n'en a pas.");

    static {
        B.pop().push("joueurs");
    }

    static final IntValue OFFERS = value("offresParJoueur", 6, 1, 45, "Offres et commandes d'un joueur, par marché.");
    static final IntValue DAYS = value("joursParOffre", 7, 1, 365,
        "Passé ce temps, une offre se retire. Son dû attend le joueur dans n'importe quel marché.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private MarketSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }
}

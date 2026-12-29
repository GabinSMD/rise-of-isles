package fr.gabinsimond.waterline.mc.tavern;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** La taverne et le marché noir de l'île de départ, dans {@code serverconfig/waterline-taverne.toml}. Relu à chaud. */
public final class TavernSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("primes");

    static final IntValue HIGHEST = value("primeLaPlusHaute", 2000, 20, 100_000,
        "Au-delà, le tavernier refuse les mises sur une même tête.");

    static {
        B.pop().push("marcheNoir");
    }

    static final IntValue SHARE = value("partDuReceleur", 60, 1, 99,
        "Ce qu'il donne d'une caisse, en pour cent de son prix d'achat au port producteur.");
    static final IntValue CRATES = value("caissesParNuit", 16, 0, 1000, "Caisses qu'il prend à chaque joueur, par nuit.");
    static final IntValue PRICES = value("prixDesRaretes", 100, 1, 10_000, "En pour cent des prix prévus.");
    static final IntValue STOCK = value("exemplaires", 3, 1, 64, "Combien de chaque rareté par nuit, pour tout le serveur.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private TavernSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }
}

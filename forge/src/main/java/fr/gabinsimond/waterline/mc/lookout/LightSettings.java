package fr.gabinsimond.waterline.mc.lookout;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les phares, dans {@code serverconfig/waterline-phares.toml}. Relu à chaud. */
public final class LightSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("signalement");

    private static final DoubleValue DELAY = B.comment(
        "Minutes entre le passage d'un navire et son signe sur la carte : on apprend où il était, pas où il est.")
        .defineInRange("delai", 2.0, 0.0, 60.0);
    private static final DoubleValue MEMORY = B.comment("Minutes pendant lesquelles ce signe reste ensuite sur la carte.")
        .defineInRange("memoire", 6.0, 0.5, 120.0);

    static {
        B.pop().push("public");
    }

    static final IntValue PUBLIC_RANGE = value("portee", 500, 0, 5000,
        "Jusqu'où un phare public voit un grand navire, en blocs. Un petit se voit de moins loin. À 0, les phares publics dorment.");
    static final IntValue EVERY = value("uneIleSur", 4, 0, 100,
        "Une île sauvage sur tant porte un phare public. À 0, seuls les ports en ont un.");

    static {
        B.pop().push("equipage");
    }

    static final IntValue CREW_RANGE = value("portee", 700, 0, 5000,
        "Jusqu'où le phare d'un équipage voit un grand navire, en blocs.");
    static final IntValue PRICE = value("prix", 150, 0, 100_000, "Doublons pour bâtir un phare sur une île que l'on tient.");
    static final IntValue LIT = value("allumes", 3, 0, 100,
        "Combien de phares un équipage garde allumés à la fois : un empire ne voit pas toute la mer.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private LightSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }

    static long delay() {
        return Math.round(DELAY.get() * 60_000);
    }

    static long memory() {
        return Math.round(MEMORY.get() * 60_000);
    }
}

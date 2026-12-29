package fr.gabinsimond.waterline.mc.season;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Le rang de saison, dans {@code serverconfig/waterline-rang.toml} du monde. */
public final class SeasonSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("rang");

    static final BooleanValue ACTIVE = B
        .comment("Gagner de l'expérience de saison. Coupé, chacun garde ce qu'il a déjà.")
        .define("actif", true);
    static final IntValue PACE = B
        .comment("Vitesse, en pour cent. À 100, quatre heures par semaine mènent à Légende en huit semaines.")
        .defineInRange("vitesse", 100, 1, 10_000);
    static final BooleanValue TITLES = B
        .comment("Montrer le rang après le nom, dans la discussion. Un Mousse n'en montre pas.")
        .define("rangDansLaDiscussion", true);

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private SeasonSettings() {}
}

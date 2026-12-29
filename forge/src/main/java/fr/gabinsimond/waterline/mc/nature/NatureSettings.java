package fr.gabinsimond.waterline.mc.nature;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les bêtes de passage et la cueillette, dans {@code serverconfig/waterline-nature.toml}. Relu à chaud. */
public final class NatureSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("betes");

    static final IntValue GULLS = value("mouettes", 7, 0, 40, "Mouettes autour d'un port. Il faut le mod Alex's Mobs.");
    static final IntValue PARROTS = value("perroquets", 4, 0, 40, "Perroquets autour d'un port.");
    static final IntValue MONKEYS = value("singes", 4, 0, 40, "Singes autour d'un joueur, en jungle. Il faut Alex's Mobs.");
    static final IntValue TORTOISES = value("tortues", 2, 0, 40, "Tortues géantes autour d'un joueur, sur une île chaude.");

    static {
        B.pop().push("escorte");
    }

    static final IntValue DOLPHINS = value("chancesDeDauphins", 25, 0, 100,
        "Chances sur cent, à chaque minute sous voiles au large, qu'un banc de dauphins rejoigne le navire.");
    static final IntValue WHALES = value("chancesDeBaleine", 8, 0, 100, "La même chose pour une baleine.");
    static final IntValue MINUTES = value("minutes", 4, 1, 60, "Le temps qu'une baleine reste près du navire.");

    static {
        B.pop().push("cueillette");
    }

    static final IntValue PURSE = value("doublonsParJour", 30, 0, 10_000,
        "Ce que les marchands donnent en tout à un joueur pour ses plantes, par jour de Minecraft.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private NatureSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }
}

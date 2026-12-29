package fr.gabinsimond.waterline.mc.mooring;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** La rade, les barques et le passeur, dans {@code serverconfig/waterline-mouillage.toml} du monde. */
public final class MooringSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("rade");

    static final IntValue SHOAL = B
        .comment("Largeur des hauts-fonds autour de l'île de départ, en blocs. Le courant en repousse les navires ;"
            + " les barques passent. À 0, les navires vont jusqu'au rivage.")
        .defineInRange("hautsFonds", 24, 0, 200);
    static final IntValue WIDTH = B
        .comment("Largeur de la rade, au-delà des hauts-fonds. Un navire à l'ancre y est protégé, et personne n'y tire.")
        .defineInRange("largeur", 90, 20, 400);

    static {
        B.pop().push("barques");
    }

    static final IntValue SEATS = B
        .comment("Places dans une barque.")
        .defineInRange("places", 5, 1, 5);
    static final IntValue LOAN = B
        .comment("Une barque prêtée par le passeur, et laissée vide, disparaît après ce temps, en secondes.")
        .defineInRange("secondesDuPret", 90, 10, 3600);

    static {
        B.pop().push("passeur");
    }

    static final BooleanValue FERRY = B
        .comment("Le passeur mène sans navire de l'île de départ à Port-Braise, et retour. Il ne prend pas de marchandises.")
        .define("traverse", true);

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private MooringSettings() {}
}

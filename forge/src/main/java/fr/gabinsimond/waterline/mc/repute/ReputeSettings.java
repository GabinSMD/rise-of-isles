package fr.gabinsimond.waterline.mc.repute;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** La réputation, dans {@code serverconfig/waterline-reputation.toml} du monde. */
public final class ReputeSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("reputation");

    static final BooleanValue ACTIVE = B
        .comment("Compter les actes. Coupé, tout le monde est traité en marin libre, et personne ne perd sa réputation.")
        .define("active", true);
    static final IntValue PACE = B
        .comment("Vitesse, en pour cent. À 100, deux marchands pillés font un forban.")
        .defineInRange("vitesse", 100, 1, 1000);
    static final IntValue FAVOUR = B
        .comment("Ce que le port ami accorde à l'achat et à la vente, en pour cent. Le double au bout de l'échelle.")
        .defineInRange("gesteDuPort", 5, 0, 30);
    static final IntValue PARDON = B
        .comment("Prix de la grâce à Fort-Galet, en doublons par point à effacer.")
        .defineInRange("prixDeLaGrace", 8, 0, 1000);
    static final BooleanValue TITLES = B
        .comment("Montrer la réputation après le nom, dans la discussion et au-dessus de la tête.")
        .define("apresLeNom", true);

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private ReputeSettings() {}
}

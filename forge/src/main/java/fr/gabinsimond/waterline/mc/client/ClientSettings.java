package fr.gabinsimond.waterline.mc.client;

import fr.gabinsimond.waterline.mc.client.dress.Tint;
import net.minecraftforge.common.ForgeConfigSpec;

/** Les réglages de chaque joueur, dans {@code config/waterline-client.toml}. */
public final class ClientSettings {

    static final ForgeConfigSpec.BooleanValue FULL;
    public static final ForgeConfigSpec.EnumValue<Tint> TINT;
    public static final ForgeConfigSpec.BooleanValue WIND;
    public static final ForgeConfigSpec.IntValue GUSTS;
    public static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder().push("affichage");
        FULL = builder.comment("Mac à écran Retina : true rend l'image plus fine, mais calcule "
            + "quatre fois plus de pixels et fait chauffer la machine. Se lit au démarrage.")
            .define("pleine_definition", false);
        TINT = builder.comment("La couleur des écrans. Se choisit aussi dans le menu pause.")
            .defineEnum("couleur", Tint.GOUDRON);
        WIND = builder.comment("À bord, le cadran du vent dans le coin de l'écran.").define("cadran_du_vent", true);
        GUSTS = builder.comment("Traînées de vent et embruns, en pour cent. À 0, il n'y en a pas.")
            .defineInRange("trainees_de_vent", 100, 0, 200);
        SPEC = builder.pop().build();
    }

    private ClientSettings() {}
}

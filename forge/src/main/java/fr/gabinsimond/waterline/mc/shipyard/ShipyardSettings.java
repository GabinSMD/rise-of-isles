package fr.gabinsimond.waterline.mc.shipyard;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Le chantier naval, dans {@code serverconfig/waterline-chantier.toml} du monde. */
public final class ShipyardSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("chantier");

    static final IntValue PLANS = B
        .comment("Prix des plans, en pour cent. À 100, de 30 doublons pour la pinasse à 800 pour le trois-mâts.")
        .defineInRange("prixDesPlans", 100, 0, 10_000);
    static final IntValue LABOUR = B
        .comment("Prix d'une construction, en pour cent. À 100, de 20 doublons à 1000. "
            + "Plus bas, les canons du bord coûtent moins cher qu'au comptoir.")
        .defineInRange("prixDesConstructions", 100, 0, 10_000);

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private ShipyardSettings() {}
}

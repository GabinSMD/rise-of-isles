package fr.gabinsimond.waterline.mc.ship;

import fr.gabinsimond.waterline.core.FloodConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/**
 * La marche et le naufrage de tous les navires, dans {@code serverconfig/waterline-navires.toml} du monde. Relu à chaud.
 */
public final class ShipSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("navires");

    private static final IntValue SPEED = value("vitesse", 100, 25, 300,
        "La vitesse de tous les navires, en pour cent. Un petit reste plus vif qu'un grand.");
    private static final IntValue TURN = value("virage", 100, 25, 300, "Leur vitesse de virage, en pour cent.");
    private static final IntValue LADEN = value("ralentissementDesCaisses", 20, 0, 90,
        "Ce que la cargaison peut leur coûter au plus, en pour cent de leur vitesse.");
    private static final IntValue LEAK = value("voiesDEau", 100, 0, 1000,
        "Le débit des trous, en pour cent. À 0, plus rien ne coule.");
    private static final IntValue FILL = value("secondesPourRemplirUneCale", 100, 5, 3600,
        "Même éventrée, une cale ne se remplit jamais plus vite. C'est le temps laissé pour réparer ou fuir.");
    private static final IntValue DRAIN = value("secondesPourViderUneCale", 300, 0, 36_000,
        "Les pompes du bord, qui marchent seules : un trou isolé ne coule pas un grand navire. À 0, il n'y en a pas.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    /** Tout d'un bloc : le thread physique le lit pendant qu'on le change. */
    public record Tuning(double speed, double turn, double laden, FloodConfig flood) {}

    private static volatile Tuning tuning = new Tuning(1, 1, 0.2, FloodConfig.defaults());

    private ShipSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }

    public static Tuning tuning() {
        return tuning;
    }

    /** Du thread serveur : lui seul lit le fichier. */
    public static void refresh() {
        FloodConfig plan = FloodConfig.defaults();
        tuning = new Tuning(SPEED.get() / 100.0, TURN.get() / 100.0, LADEN.get() / 100.0,
            new FloodConfig(plan.dischargeCoefficient(), plan.gravity(), plan.rateMultiplier() * LEAK.get() / 100.0,
                FILL.get(), DRAIN.get()));
    }
}

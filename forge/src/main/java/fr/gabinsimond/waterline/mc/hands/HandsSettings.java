package fr.gabinsimond.waterline.mc.hands;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les marins engagés, dans {@code serverconfig/waterline-marins.toml} du monde. */
public final class HandsSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("marins");

    public static final IntValue MOST = value("auPlus", 4, 0, 12,
        "Marins qu'un joueur seul peut engager. Chaque compagnon connecté de son équipage prend la place de l'un d'eux.");
    static final IntValue FEE = value("primeEnPourCent", 100, 0, 1000, "Prime d'engagement, en pour cent du prix prévu.");
    static final IntValue WAGE = value("solde", 2, 0, 1000, "Doublons par marin à chaque solde.");
    static final IntValue WAGE_MINUTES = value("minutesParSolde", 20, 1, 600,
        "Temps de mer entre deux soldes. À quai ou loin du navire, il ne passe pas.");
    static final IntValue RANGE = value("porteeDesCanons", 75, 10, 150, "Au-delà, vos canonniers ne tirent pas. En blocs.");
    static final IntValue ERROR = value("dispersion", 30, 0, 200, "En dixièmes de degré : plus c'est grand, plus ils manquent.");
    static final IntValue GESTURE = value("ticksParGeste", 40, 5, 400,
        "Temps d'un geste de canonnier : nettoyer, mettre la poudre, mettre le boulet. Un joueur va plus vite.");
    static final IntValue MEND = value("ticksParReparation", 60, 5, 1200, "Temps pour remplacer un bloc ou recoudre une voile.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private HandsSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }
}

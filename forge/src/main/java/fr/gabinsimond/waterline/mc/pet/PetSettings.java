package fr.gabinsimond.waterline.mc.pet;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Les familiers à aptitude, dans {@code serverconfig/waterline-familiers.toml} du monde. */
public final class PetSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("familiers");

    static final IntValue LUCK = value("chancesDApprivoiser", 33, 1, 100, "Chances sur cent qu'une friandise suffise.");
    static final IntValue WILD = value("sauvages", 2, 0, 20,
        "Bêtes de chaque espèce qu'on peut croiser autour d'un joueur, là où elles vivent. Zéro : aucune.");
    static final IntValue SULK = value("secondesDeBouderie", 120, 0, 3600,
        "Frappé, un familier lâche ce qu'il porte et ne travaille plus pendant ce temps. Il ne meurt jamais.");

    static {
        B.pop().push("singe");
    }

    static final IntValue REACH = value("portee", 10, 2, 32, "Jusqu'où il va chercher un objet au sol, en blocs.");
    static final IntValue THROW = value("porteeDuVol", 16, 4, 32, "Jusqu'où le sifflet l'envoie faire les poches, en blocs.");
    static final BooleanValue ROB_PLAYERS = B.comment("S'il peut voler les joueurs. Les monstres et marins ennemis, toujours.")
        .define("volerLesJoueurs", true);
    static final IntValue HANDFUL = value("priseAuPlus", 4, 1, 64, "Objets pris au plus à un joueur, d'une seule pile.");
    static final IntValue THIEF_PAUSE = value("minutesEntreDeuxVols", 10, 0, 1440,
        "Entre deux vols d'un même maître sur des joueurs.");
    static final IntValue VICTIM_PAUSE = value("minutesDeRepitDuVole", 30, 0, 1440,
        "Un joueur volé ne peut plus l'être pendant ce temps, par personne.");
    static final IntValue MONSTER_PAUSE = value("secondesEntreDeuxMonstres", 30, 0, 3600,
        "Entre deux vols sur des monstres ou des marins. Chacun ne se vole qu'une fois.");

    static {
        B.pop().push("perroquet");
    }

    static final IntValue WATCH = value("porteeDeGarde", 32, 8, 96, "Jusqu'où il voit ennemis et inconnus, en blocs.");
    static final IntValue SAILS = value("porteeDesVoiles", 220, 0, 400, "Jusqu'où il voit un navire en route, en blocs. Zéro : jamais.");

    static {
        B.pop().push("ermite");
    }

    static final IntValue DIG_PAUSE = value("secondesEntreDeuxFouilles", 120, 5, 7200, "Entre deux fouilles.");
    static final IntValue DIGS = value("fouillesParJour", 10, 0, 1000, "Trouvailles par jour de Minecraft et par joueur.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private PetSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }
}

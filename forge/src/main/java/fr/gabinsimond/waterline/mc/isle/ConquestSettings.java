package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Rules;
import java.time.DateTimeException;
import java.time.ZoneId;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/**
 * Les règles de la conquête, dans {@code serverconfig/waterline-server.toml} du monde. Relu à chaud :
 * changer une valeur ne demande pas de redémarrer.
 */
public final class ConquestSettings {

    private static final Rules PLAN = Rules.defaults();
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("conquete");

    private static final IntValue SEASON = value("semainesParSaison", PLAN.seasonWeeks(), 1, 52,
        "Durée d'une saison, en semaines. Elle finit le soir suivant, à l'heure des batailles : le premier est couronné "
            + "et les îles se libèrent. La raccourcir en cours de saison peut la finir aussitôt.");
    private static final IntValue REST = value("heuresEntreSaisons", PLAN.restHours(), 0, 336,
        "Heures entre un couronnement et l'ouverture de la saison suivante.");
    private static final IntValue BLOCKADE = value("minutesDeBlocus", PLAN.blockadeMinutes(), 1, 240,
        "Temps à tenir les eaux d'une île pour annoncer la bataille.");
    public static final IntValue HOUR = value("heureDesBatailles", PLAN.battleHour(), 0, 23,
        "Heure des batailles, dans le fuseau ci-dessous.");
    private static final IntValue NOTICE = value("preavisMinutes", PLAN.noticeMinutes(), 0, 2880,
        "Temps minimal entre la fin du blocus et la bataille.");
    private static final IntValue BATTLE = value("minutesDeBataille", PLAN.battleMinutes(), 1, 240,
        "Passé ce temps, l'île est défendue.");
    private static final IntValue HOLD = value("secondesAuMat", PLAN.holdSeconds(), 5, 3600,
        "Temps à tenir seul le pied du mât pour gagner.");
    private static final IntValue TRUCE = value("heuresDeTreve", PLAN.truceHours(), 0, 336,
        "Répit d'une île après une bataille.");
    private static final IntValue FREE = value("ilesSansEntretien", PLAN.freeIsles(), 0, 100,
        "Nombre d'îles tenues sans rien livrer.");
    private static final IntValue CRATES = value("caissesParIle", PLAN.cratesPerIsle(), 0, 100,
        "Caisses à livrer par semaine, sur place, à la première île au-delà.");
    private static final IntValue MORE = value("caissesDePlus", PLAN.cratesMore(), 0, 100,
        "Caisses de plus à chacune des îles suivantes : la mer est sans fin, la cale ne l'est pas.");
    private static final IntValue YIELD = value("doublonsParJour", PLAN.dailyYield(), 0, 10_000,
        "Production quotidienne d'une île.");
    private static final IntValue KEPT = value("joursDeProduction", PLAN.yieldDays(), 1, 30,
        "Jours de production qu'une île garde au plus.");
    private static final IntValue FEARED = value("ilesDuMeneur", PLAN.crownFrom(), 1, 100,
        "À partir de tant d'îles, une prime tombe et les autres peuvent s'allier.");
    private static final IntValue BOUNTY = value("prime", PLAN.bounty(), 0, 10_000,
        "Prime sur ses navires, pour chaque île à partir de ce nombre.");
    private static final ForgeConfigSpec.ConfigValue<String> ZONE = B
        .comment("Fuseau horaire des batailles.")
        .define("fuseau", PLAN.zone().getId(), ConquestSettings::zone);

    public static final BooleanValue PROTECTED = B.pop().push("protection")
        .comment("Sur une île tenue, seul son équipage bâtit, casse et ouvre les coffres.")
        .define("ilesProtegees", true);
    static final BooleanValue CANNONS = B
        .comment("Pendant la bataille, les canons des deux camps cassent les bâtiments. Jamais le sol.")
        .define("canonsSurBatiments", true);
    static final IntValue JOURNAL = value("joursDeJournal", 14, 1, 90,
        "Jours pendant lesquels on peut remettre une île comme avant.");

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private ConquestSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }

    private static boolean zone(Object id) {
        try {
            return id instanceof String text && ZoneId.of(text) != null;
        } catch (DateTimeException unknown) {
            return false;
        }
    }

    static Rules rules() {
        return new Rules(SEASON.get(), BLOCKADE.get(), HOUR.get(), NOTICE.get(), BATTLE.get(),
            HOLD.get(), TRUCE.get(), FREE.get(), CRATES.get(), MORE.get(), YIELD.get(), KEPT.get(),
            FEARED.get(), BOUNTY.get(), REST.get(), ZoneId.of(ZONE.get()));
    }
}

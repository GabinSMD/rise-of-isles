package fr.gabinsimond.waterline.mc.sea;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/** Le trafic de tous les jours, dans {@code serverconfig/waterline-trafic.toml} du monde. */
public final class TrafficSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("trafic");

    static final BooleanValue ACTIVE = B
        .comment("Éteint, plus aucun marchand ni patrouille. Les événements de mer n'en dépendent pas.")
        .define("actif", true);
    static final IntValue MERCHANTS = value("marchands", 9, 0, 60,
        "Navires marchands en route dans tout l'archipel. Loin des joueurs, ils ne coûtent rien.");
    static final IntValue PATROLS = value("patrouilles", 4, 0, 30, "Frégates de la Marine royale en patrouille.");
    static final IntValue SHOWN = value("visiblesAuPlus", 4, 0, 20,
        "Ceux qui sont de vrais navires au même moment, près des joueurs, sur tout le serveur. C'est ce nombre qui coûte.");
    static final IntValue CALL = value("minutesDEscale", 3, 0, 120, "Temps au mouillage devant un port, à peu près.");
    static final IntValue REPLACED = value("minutesAvantRemplacement", 15, 0, 1440,
        "Un navire coulé ou pris est remplacé par un autre après ce temps.");

    static final IntValue MERCHANT_SPEED;
    static final IntValue MERCHANT_CRATES;
    static final IntValue PATROL_SPEED;
    static final IntValue PATROL_CHASE;
    static final IntValue PATROL_CREW;
    static final IntValue PATROL_HOARD;
    static final IntValue PATROL_SIGHT;
    static final IntValue SUMMONS;
    static final IntValue GRUDGE;
    static final IntValue BOUNTY;

    static {
        B.pop().push("marchand");
        MERCHANT_SPEED = value("vitesse", 25, 5, 100, "En dixièmes de bloc par seconde.");
        MERCHANT_CRATES = value("caisses", 4, 0, 8, "Caisses à son bord en quittant un port. Celles qu'on lui prend ne reviennent pas en route.");

        B.pop().push("marine");
        PATROL_SPEED = value("vitesse", 30, 5, 100, "En patrouille, en dixièmes de bloc par seconde.");
        PATROL_CHASE = value("vitesseDeChasse", 42, 5, 150, "En chasse. Le pirate, lui, est réglé dans waterline-mer.toml.");
        PATROL_CREW = value("marins", 9, 1, 20, "Marins à bord.");
        PATROL_HOARD = value("doublonsDuCoffre", 40, 0, 10_000, "Doublons dans le coffre du bord.");
        PATROL_SIGHT = value("vue", 200, 40, 280, "Jusqu'où elle reconnaît un pirate ou un navire recherché, en blocs.");
        SUMMONS = value("secondesDeSommation", 20, 0, 300, "Entre l'ordre de s'arrêter et le premier coup de canon, face à un joueur.");
        GRUDGE = value("minutesDeRancune", 15, 0, 1440,
            "Qui attaque un marchand ou la Marine est chassé pendant ce temps, à chaque patrouille croisée.");
        BOUNTY = value("primeRecherchee", 100, 0, 100_000,
            "À partir de cette prime à la taverne, la Marine chasse aussi ce joueur. À 0, les primes ne la regardent pas.");
    }

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private TrafficSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }
}

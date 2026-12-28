package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.SeaEvent;
import java.util.EnumMap;
import java.util.Map;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

/**
 * Les événements de mer, dans {@code serverconfig/waterline-mer.toml} du monde. Relu à chaud : changer une valeur ne
 * demande pas de redémarrer.
 */
public final class SeaSettings {

    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder().push("evenements");

    static final BooleanValue ACTIVE = B
        .comment("Éteint, plus rien n'arrive tout seul. La commande /naval evenement marche toujours.")
        .define("actifs", true);
    static final IntValue SOONEST = value("minutesEntreDeuxMin", 5, 1, 240,
        "Temps en mer entre deux événements, au plus court. Il ne passe ni à terre, ni à quai.");
    static final IntValue LATEST = value("minutesEntreDeuxMax", 10, 1, 240,
        "Le même temps, au plus long.");
    private static final Map<SeaEvent, IntValue> ODDS = new EnumMap<>(SeaEvent.class);

    static {
        ODDS.put(SeaEvent.PIRATE, value("chancesPirate", 35, 0, 1000,
            "Les chances de chaque événement, l'une par rapport à l'autre. À 0, il n'arrive jamais."));
        ODDS.put(SeaEvent.CONVOI, value("chancesConvoi", 30, 0, 1000, "Le convoi marchand."));
        ODDS.put(SeaEvent.TEMPETE, value("chancesTempete", 15, 0, 1000, "La tempête."));
        ODDS.put(SeaEvent.TRESOR, value("chancesTresor", 20, 0, 1000, "La carte au trésor, dans une bouteille."));
    }

    static final IntValue SHIPS = value("naviresAuPlus", 4, 0, 20,
        "Navires sans joueur en mer au même moment, sur tout le serveur.");
    static final IntValue LINGER = value("minutesDesEpaves", 10, 1, 240,
        "Temps avant qu'une épave ou un navire abandonné de ce genre disparaisse.");

    static final IntValue PIRATE_SPEED;
    static final IntValue PIRATE_CREW;
    static final IntValue PIRATE_BOARDERS;
    static final IntValue PIRATE_BLOW;
    static final IntValue PIRATE_RANGE;
    static final IntValue PIRATE_RELOAD;
    static final IntValue PIRATE_CHARGES;
    static final IntValue PIRATE_ERROR;
    static final IntValue PIRATE_CHASE;
    static final IntValue PIRATE_BOUNTY;
    static final IntValue PIRATE_HOARD;
    static final IntValue PIRATE_MAP;
    static final BooleanValue PRIZES;

    static final IntValue CONVOY_SHIPS;
    static final IntValue CONVOY_SPEED;
    static final IntValue CONVOY_CREW;
    static final IntValue CONVOY_CRATES;

    static final IntValue STORM_NOTICE;
    static final IntValue STORM_MINUTES;
    static final IntValue STORM_WIND;
    static final IntValue STORM_SWELL;
    static final IntValue STORM_TEAR;
    static final IntValue STORM_CRATES;

    static final IntValue TREASURE_DOUBLOONS;
    static final IntValue TREASURE_CRATES;
    static final IntValue TREASURE_NEAREST;
    static final IntValue TREASURE_FARTHEST;
    static final IntValue TREASURE_AMBUSH;

    static {
        B.pop().push("pirate");
        PIRATE_SPEED = value("vitesse", 40, 5, 150, "En dixièmes de bloc par seconde.");
        PIRATE_CREW = value("marins", 7, 1, 11, "Marins à bord.");
        PIRATE_BOARDERS = value("assaillants", 2, 1, 11,
            "À l'abordage, combien quittent leur poste en même temps. Les autres attendent leur tour.");
        PIRATE_BLOW = value("degats", 3, 0, 40, "Dégâts d'un coup de sabre, en demi-cœurs, avant l'armure.");
        PIRATE_RANGE = value("distanceDeCombat", 38, 15, 90, "La distance où il se met par le travers, en blocs.");
        PIRATE_RELOAD = value("secondesParCoup", 14, 2, 300, "Temps de rechargement de chaque pièce. Il en a trois par bord.");
        PIRATE_CHARGES = value("gargousses", 1, 1, 3, "Gargousses par coup : avec trois, il perce tout.");
        PIRATE_ERROR = value("dispersion", 35, 0, 200, "En dixièmes de degré : plus c'est grand, plus il manque.");
        PIRATE_CHASE = value("minutesDePoursuite", 8, 1, 120, "Après ce temps, il abandonne.");
        PIRATE_BOUNTY = value("prime", 40, 0, 10_000, "Doublons à qui le coule, ou à qui vient à bout de son équipage.");
        PIRATE_HOARD = value("doublonsDuCoffre", 30, 0, 10_000, "Doublons dans le coffre du capitaine.");
        PIRATE_MAP = value("chancesDeCarte", 50, 0, 100, "Chances sur cent qu'une carte au trésor soit dans ce coffre.");
        PRIZES = B.comment("Une fois l'équipage vaincu, un joueur peut prendre la barre et garder le navire, marchand compris.")
            .define("naviresAPrendre", true);

        B.pop().push("convoi");
        CONVOY_SHIPS = value("navires", 2, 1, 4, "Navires marchands d'un convoi.");
        CONVOY_SPEED = value("vitesse", 22, 5, 150, "En dixièmes de bloc par seconde.");
        CONVOY_CREW = value("marins", 4, 0, 10, "Marins par navire. Ils ne se battent que si on les frappe.");
        CONVOY_CRATES = value("caisses", 6, 0, 8, "Caisses à revendre, sur le pont de chaque navire.");

        B.pop().push("tempete");
        STORM_NOTICE = value("secondesDePreavis", 45, 0, 600, "Le temps d'affaler les voiles.");
        STORM_MINUTES = value("minutes", 4, 1, 60, "Sa durée.");
        STORM_WIND = value("vent", 140, 100, 300, "Poussée des voiles pendant la tempête, en pour cent.");
        STORM_SWELL = value("houle", 10, 0, 40, "Force de la houle. À 40, un navire trop haut chavire.");
        STORM_TEAR = value("secondesParDechirure", 6, 0, 600,
            "Un pan de voile hissée se déchire d'un cran toutes les tant de secondes. À 0, jamais.");
        STORM_CRATES = value("caissesALaDerive", 3, 0, 16, "Caisses perdues par d'autres, à repêcher après la tempête.");

        B.pop().push("tresor");
        TREASURE_DOUBLOONS = value("doublons", 60, 0, 10_000, "Doublons dans le coffre enterré.");
        TREASURE_CRATES = value("caisses", 2, 0, 16, "Caisses à revendre dans le coffre.");
        TREASURE_NEAREST = value("distanceMin", 400, 0, 20_000, "Distance de l'île au trésor, au plus près, en blocs.");
        TREASURE_FARTHEST = value("distanceMax", 2200, 1200, 50_000, "Au plus loin.");
        TREASURE_AMBUSH = value("gardiens", 2, 0, 10, "Pirates qui surgissent quand on ouvre le coffre.");
    }

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private SeaSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }

    static Map<SeaEvent, Integer> odds() {
        Map<SeaEvent, Integer> odds = new EnumMap<>(SeaEvent.class);
        ODDS.forEach((event, chances) -> odds.put(event, chances.get()));
        return odds;
    }
}

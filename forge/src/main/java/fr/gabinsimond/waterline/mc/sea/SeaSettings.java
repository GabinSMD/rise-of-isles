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

    public static final BooleanValue ACTIVE = B
        .comment("Éteint, plus rien n'arrive tout seul. La commande /naval evenement marche toujours.")
        .define("actifs", true);
    public static final IntValue SOONEST = value("minutesEntreDeuxMin", 5, 1, 240,
        "Temps en mer entre deux événements, au plus court. Il ne passe ni à terre, ni à quai.");
    public static final IntValue LATEST = value("minutesEntreDeuxMax", 10, 1, 240,
        "Le même temps, au plus long.");
    private static final Map<SeaEvent, IntValue> ODDS = new EnumMap<>(SeaEvent.class);

    static {
        ODDS.put(SeaEvent.PIRATE, value("chancesPirate", 35, 0, 1000,
            "Les chances de chaque événement, l'une par rapport à l'autre. À 0, il n'arrive jamais."));
        ODDS.put(SeaEvent.CONVOI, value("chancesConvoi", 30, 0, 1000, "Le convoi marchand."));
        ODDS.put(SeaEvent.TEMPETE, value("chancesTempete", 15, 0, 1000, "La tempête."));
        ODDS.put(SeaEvent.TRESOR, value("chancesTresor", 20, 0, 1000, "La carte au trésor, dans une bouteille."));
        ODDS.put(SeaEvent.KRAKEN, value("chancesKraken", 5, 0, 1000, "Le kraken. Rare, pour qu'on en parle longtemps."));
        ODDS.put(SeaEvent.SERPENT, value("chancesSerpent", 6, 0, 1000, "Le serpent de mer."));
        ODDS.put(SeaEvent.NOYES, value("chancesNoyes", 10, 0, 1000,
            "L'équipage noyé. Il ne vient que la nuit ou dans la tempête."));
    }

    public static final IntValue SHIPS = value("naviresAuPlus", 4, 0, 20,
        "Navires sans joueur en mer au même moment, sur tout le serveur.");
    static final IntValue LINGER = value("minutesDesEpaves", 10, 1, 240,
        "Temps avant qu'une épave ou un navire abandonné de ce genre disparaisse.");

    static final IntValue FIGHT_MINUTES = value("minutesDeCombat", 10, 1, 120,
        "Après ce temps, un monstre marin se lasse et s'en va.");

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

    static final IntValue WIND_BONUS;
    static final IntValue WIND_CHANGE;

    static final IntValue TREASURE_DOUBLOONS;
    static final IntValue TREASURE_CRATES;
    static final IntValue TREASURE_NEAREST;
    static final IntValue TREASURE_FARTHEST;
    static final IntValue TREASURE_AMBUSH;

    static final IntValue KRAKEN_LIFE;
    static final IntValue KRAKEN_LIFE_PER_HAND;
    static final IntValue KRAKEN_ARMS;
    static final IntValue KRAKEN_ARMS_MOST;
    static final IntValue KRAKEN_ARM_LIFE;
    static final IntValue KRAKEN_BLOW;
    static final IntValue KRAKEN_SQUEEZE;
    static final IntValue KRAKEN_BREACH;
    static final IntValue KRAKEN_SURFACED;
    static final IntValue KRAKEN_BOUNTY;
    static final IntValue KRAKEN_CRATES;

    static final IntValue SERPENT_LIFE;
    static final IntValue SERPENT_LIFE_PER_HAND;
    static final IntValue SERPENT_BLOW;
    static final IntValue SERPENT_BOUNTY;
    static final IntValue SERPENT_CRATES;
    static final IntValue REVENANTS;
    static final IntValue REVENANT_BLOW;
    static final IntValue CAPTAIN_LIFE;
    static final IntValue CAPTAIN_LIFE_PER_HAND;
    static final IntValue CAPTAIN_BLOW;
    static final IntValue CAPTAIN_SWEEP;
    static final IntValue CAPTAIN_BOUNTY;
    static final IntValue CAPTAIN_CRATES;
    static final IntValue CRAB_ODDS;
    static final IntValue CRAB_LIFE;
    static final IntValue CRAB_LIFE_PER_HAND;
    static final IntValue CRAB_BLOW;
    static final IntValue CRAB_SLAM;
    static final IntValue CRAB_BOUNTY;
    static final BooleanValue CALLS;
    static final IntValue CALL_SOONEST;
    static final IntValue CALL_LATEST;
    private static final Map<SeaEvent, IntValue> CALL_ODDS = new EnumMap<>(SeaEvent.class);
    static final IntValue CALL_NEAREST;
    static final IntValue CALL_FARTHEST;
    static final IntValue CALL_RADIUS;
    static final IntValue CALL_NARROW;
    static final IntValue CALL_MINUTES;
    static final IntValue CALL_DOUBLOONS;
    static final IntValue CALL_REST;
    static final IntValue CALL_GUARDS;
    static final IntValue CALL_CRATES;
    static final IntValue CASTAWAY_PURSE;
    static final IntValue FAIR_MINUTES;
    static final IntValue FAIR_PRICE;
    static final IntValue RACE_MINUTES;
    static final IntValue RACE_LENGTH;
    static final IntValue RACE_PRIZE;
    static final IntValue RACE_FINISH;
    static final IntValue GHOST_CREW;
    static final IntValue GHOST_BOUNTY;
    static final IntValue GHOST_CRATES;
    static final IntValue GALLEON_ROUTE;
    static final IntValue GALLEON_SPEED;
    static final IntValue GALLEON_CREW;
    static final IntValue GALLEON_CREW_PER_HAND;
    static final IntValue GALLEON_CRATES;
    static final IntValue GALLEON_SHARE;
    static final IntValue SIREN_PRICE;
    static final IntValue SIREN_ODDS;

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
        STORM_WIND = value("vent", 140, 100, 300, "Poussée des voiles pendant la tempête, en pour cent. Le vent qu'on voit force d'autant.");
        STORM_SWELL = value("houle", 10, 0, 40, "Force de la houle. À 40, un navire trop haut chavire.");
        STORM_TEAR = value("secondesParDechirure", 6, 0, 600,
            "Un pan de voile hissée se déchire d'un cran toutes les tant de secondes. À 0, jamais.");
        STORM_CRATES = value("caissesALaDerive", 3, 0, 16, "Caisses perdues par d'autres, à repêcher après la tempête.");

        B.pop().push("vent");
        WIND_BONUS = value("pousseeDansLeDos", 30, 0, 200,
            "Poussée des voiles en plus quand il est dans le dos, en pour cent. De côté ou de face, il ne freine jamais. "
                + "À 0, il ne fait que se voir.");
        WIND_CHANGE = value("changement", 100, 0, 1000,
            "La vitesse à laquelle il tourne et force, en pour cent. À 0, il ne change jamais, hors tempête.");

        B.pop().push("tresor");
        TREASURE_DOUBLOONS = value("doublons", 60, 0, 10_000, "Doublons dans le coffre enterré.");
        TREASURE_CRATES = value("caisses", 2, 0, 16, "Caisses à revendre dans le coffre.");
        TREASURE_NEAREST = value("distanceMin", 400, 0, 20_000, "Distance de l'île au trésor, au plus près, en blocs.");
        TREASURE_FARTHEST = value("distanceMax", 2200, 1200, 50_000, "Au plus loin.");
        TREASURE_AMBUSH = value("gardiens", 2, 0, 10, "Pirates qui surgissent quand on ouvre le coffre.");

        B.pop().push("kraken");
        KRAKEN_LIFE = value("vie", 240, 1, 900, "Sa vie, en demi-cœurs, avant de compter l'équipage.");
        KRAKEN_LIFE_PER_HAND = value("vieParMarin", 120, 0, 500, "Vie de plus par joueur à bord. Mille au plus en tout.");
        KRAKEN_ARMS = value("tentacules", 2, 0, 12, "Tentacules à chaque assaut, avant d'en compter un par joueur à bord.");
        KRAKEN_ARMS_MOST = value("tentaculesAuPlus", 8, 1, 12, "Jamais plus, quel que soit l'équipage.");
        KRAKEN_ARM_LIFE = value("vieTentacule", 30, 1, 500, "Demi-cœurs à ôter pour trancher un tentacule.");
        KRAKEN_BLOW = value("degats", 6, 0, 40, "Dégâts d'un tentacule qui s'abat, en demi-cœurs, avant l'armure.");
        KRAKEN_SQUEEZE = value("secondesParEtreinte", 9, 3, 120, "Le temps de le trancher avant que la coque ne cède.");
        KRAKEN_BREACH = value("brechesParEtreinte", 1, 0, 6, "Blocs de coque arrachés à la flottaison. À 0, il serre sans rien casser.");
        KRAKEN_SURFACED = value("secondesEnSurface", 22, 5, 120, "Le temps que sa tête reste à portée de tir.");
        KRAKEN_BOUNTY = value("prime", 60, 0, 10_000, "Doublons à chacun de ceux qui l'ont blessé.");
        KRAKEN_CRATES = value("caisses", 4, 0, 16, "Caisses qu'il rend, venues d'autres navires.");

        B.pop().push("serpent");
        SERPENT_LIFE = value("vie", 110, 1, 900, "Sa vie, en demi-cœurs, avant de compter l'équipage.");
        SERPENT_LIFE_PER_HAND = value("vieParMarin", 60, 0, 500, "Vie de plus par joueur à bord. Mille au plus en tout.");
        SERPENT_BLOW = value("degats", 7, 0, 40, "Dégâts d'une morsure ou d'un jet d'eau, en demi-cœurs, avant l'armure.");
        SERPENT_BOUNTY = value("prime", 50, 0, 10_000, "Doublons à chacun de ceux qui l'ont blessé.");
        SERPENT_CRATES = value("caisses", 3, 0, 16, "Caisses qu'il rend, venues d'autres navires.");

        B.pop().push("noyes");
        REVENANTS = value("noyes", 2, 0, 7, "Noyés à l'abordage, avant d'en compter un par joueur à bord. Sept au plus.");
        REVENANT_BLOW = value("degats", 3, 0, 40, "Dégâts d'un noyé, en demi-cœurs, avant l'armure.");
        CAPTAIN_LIFE = value("vieDuCapitaine", 80, 1, 900, "La vie de leur capitaine, avant de compter l'équipage.");
        CAPTAIN_LIFE_PER_HAND = value("vieParMarin", 60, 0, 500, "Vie de plus par joueur à bord.");
        CAPTAIN_BLOW = value("degatsDuCapitaine", 5, 0, 40, "Dégâts d'un coup d'ancre.");
        CAPTAIN_SWEEP = value("degatsDuFauchage", 8, 0, 40, "Dégâts quand il fauche tout autour de lui.");
        CAPTAIN_BOUNTY = value("prime", 45, 0, 10_000, "Doublons à chacun de ceux qui l'ont blessé, lui ou ses hommes.");
        CAPTAIN_CRATES = value("caisses", 2, 0, 16, "Caisses qui remontent quand il tombe.");

        B.pop().push("grandCrabe");
        CRAB_ODDS = value("chances", 25, 0, 100, "Chances sur cent qu'il garde un trésor, à la place des pirates.");
        CRAB_LIFE = value("vie", 90, 1, 900, "Sa vie, en demi-cœurs, avant de compter les joueurs autour.");
        CRAB_LIFE_PER_HAND = value("vieParMarin", 60, 0, 500, "Vie de plus par joueur autour du coffre.");
        CRAB_BLOW = value("degats", 5, 0, 40, "Dégâts d'un coup de pince, en demi-cœurs, avant l'armure.");
        CRAB_SLAM = value("degatsDuFracas", 8, 0, 40, "Dégâts quand il abat ses pinces, ou surgit du sol.");
        CRAB_BOUNTY = value("prime", 40, 0, 10_000, "Doublons à chacun de ceux qui l'ont blessé.");

        B.pop().push("sirene");
        SIREN_PRICE = value("prix", 25, 0, 10_000, "Doublons contre une carte au trésor.");
        SIREN_ODDS = value("chances", 6, 0, 100, "Chances sur cent, à chaque minute passée au large, d'en voir une.");

        B.pop().push("appels");
        CALLS = B.comment("Les événements annoncés à tout le serveur, avec une zone de recherche sur la carte.")
            .define("actifs", true);
        CALL_SOONEST = value("minutesEntreDeuxMin", 20, 1, 1440,
            "Temps entre la fin d'un appel et le suivant, au plus court. Il ne passe que si quelqu'un joue.");
        CALL_LATEST = value("minutesEntreDeuxMax", 35, 1, 1440, "Le même temps, au plus long.");
        CALL_ODDS.put(SeaEvent.EPAVE, value("chancesEpave", 50, 0, 1000,
            "Les chances de chaque appel, l'une par rapport à l'autre. À 0, il n'arrive jamais."));
        CALL_ODDS.put(SeaEvent.CARGAISON, value("chancesCargaison", 50, 0, 1000, "Le navire abandonné, cale pleine."));
        CALL_ODDS.put(SeaEvent.RESCAPE, value("chancesRescape", 40, 0, 1000, "Le naufragé sur son radeau."));
        CALL_ODDS.put(SeaEvent.FOIRE, value("chancesFoire", 35, 0, 1000, "La grande foire d'un port."));
        CALL_ODDS.put(SeaEvent.COURSE, value("chancesCourse", 35, 0, 1000, "La course entre deux bouées."));
        CALL_ODDS.put(SeaEvent.FANTOME, value("chancesFantome", 120, 0, 1000,
            "Le vaisseau fantôme. Il ne sort qu'à la tombée de la nuit : le reste du temps, il ne compte pas."));
        CALL_ODDS.put(SeaEvent.GALION, value("chancesGalion", 35, 0, 1000, "Le galion chargé d'or et sa frégate."));
        CALL_NEAREST = value("distanceMin", 350, 0, 20_000, "Personne n'en est plus près que cela, en blocs.");
        CALL_FARTHEST = value("distanceMax", 1100, 300, 20_000, "Pour un joueur seul, pas plus loin que cela, sauf s'il n'y a rien à portée.");
        CALL_RADIUS = value("rayon", 260, 40, 2000, "Le premier cercle de recherche, en blocs.");
        CALL_NARROW = value("minutesParCercle", 6, 1, 240, "Le cercle se resserre deux fois, à cet intervalle.");
        CALL_MINUTES = value("minutes", 25, 2, 1440, "Après ce temps, il n'y a plus rien à trouver.");
        CALL_DOUBLOONS = value("doublons", 90, 0, 10_000,
            "Doublons d'une épave : un quart dans chacun des deux premiers coffres, le reste dans le dernier.");
        CALL_REST = value("secondesEntreCoffres", 60, 0, 3600,
            "Après un coffre, un équipage attend cela avant d'en ouvrir un autre. Les autres équipages, non.");
        CALL_GUARDS = value("noyes", 2, 0, 10, "Noyés qui surgissent à chaque coffre ouvert.");
        CALL_CRATES = value("caisses", 8, 0, 8, "Caisses à bord du navire abandonné.");
        GHOST_CREW = value("equipageDuFantome", 3, 0, 8, "Noyés à bord du vaisseau fantôme, avant d'en compter un par joueur. Huit au plus.");
        GHOST_BOUNTY = value("primeDuFantome", 60, 0, 10_000, "Doublons à chacun de ceux qui se sont battus à bord.");
        GHOST_CRATES = value("caissesDuFantome", 4, 0, 16, "Caisses qui remontent quand son capitaine tombe.");
        CASTAWAY_PURSE = value("bourseDuRescape", 50, 0, 10_000,
            "Doublons du naufragé, pour qui ne préfère pas sa carte au trésor.");
        FAIR_MINUTES = value("minutesDeFoire", 25, 2, 1440, "Durée d'une foire.");
        FAIR_PRICE = value("prixDeFoire", 200, 100, 1000,
            "Ce que la foire paie, en pour cent du prix. Chaque caisse vendue le fait baisser pour tous.");
        RACE_MINUTES = value("minutesDeCourse", 18, 2, 1440, "Temps pendant lequel on peut courir, autant de fois qu'on veut.");
        RACE_LENGTH = value("longueurDeCourse", 700, 100, 10_000, "D'une bouée à l'autre, en blocs, à un dixième près.");
        RACE_PRIZE = value("prixDeCourse", 80, 0, 10_000, "Doublons au meilleur navire, à partager entre ceux qui étaient à bord.");
        RACE_FINISH = value("doublonsALArrivee", 15, 0, 10_000, "Doublons à chaque joueur qui franchit l'arrivée, une fois.");
        GALLEON_ROUTE = value("routeDuGalion", 1800, 400, 20_000,
            "Longueur de sa route, en blocs. Au bout, il est au port et son or avec lui.");
        GALLEON_SPEED = value("vitesseDuGalion", 20, 5, 100, "En dixièmes de bloc par seconde.");
        GALLEON_CREW = value("equipageDuGalion", 4, 1, 14, "Gardes à bord, avant d'en compter pour les joueurs proches.");
        GALLEON_CREW_PER_HAND = value("gardesParJoueur", 2, 0, 14, "Gardes de plus par joueur proche. Quatorze au plus en tout.");
        GALLEON_CRATES = value("caissesDuGalion", 6, 0, 11, "Caisses à son bord.");
        GALLEON_SHARE = value("partDuGalion", 70, 0, 10_000,
            "Doublons à chacun de ceux qui l'ont attaqué, quel que soit leur nombre.");
    }

    public static final ForgeConfigSpec SPEC = B.pop().build();

    private SeaSettings() {}

    private static IntValue value(String name, int plan, int min, int max, String comment) {
        return B.comment(comment).defineInRange(name, plan, min, max);
    }

    static Map<SeaEvent, Integer> callOdds() {
        return read(CALL_ODDS);
    }

    static Map<SeaEvent, Integer> odds() {
        return read(ODDS);
    }

    private static Map<SeaEvent, Integer> read(Map<SeaEvent, IntValue> settings) {
        Map<SeaEvent, Integer> odds = new EnumMap<>(SeaEvent.class);
        settings.forEach((event, chances) -> odds.put(event, chances.get()));
        return odds;
    }
}

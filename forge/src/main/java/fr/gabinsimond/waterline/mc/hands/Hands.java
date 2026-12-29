package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.core.crew.Muster;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.ship.ShipBlocks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Les marins que les joueurs engagent pour ne pas naviguer seuls. Ils servent un capitaine, à bord du navire dont il a pris la
 * barre en dernier, et tiennent la place des compagnons qui manquent : plus il y a de joueurs dans l'équipage, moins ils sont.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Hands {

    /** Le capitaine plus loin que cela, ils mettent en panne et l'attendent. */
    private static final double LEASH = 110;
    /** Un navire amarré à cette distance de la taverne, les nouveaux y montent d'eux-mêmes. */
    private static final double HAIL = 250;

    private static final Map<UUID, ShipHands> CREWS = new HashMap<>();

    private Hands() {}

    // ------------------------------------------------------------------ vivre

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD) {
            return;
        }
        HandsLedger ledger = HandsLedger.of(level.getServer());
        Map<Long, Integer> aboard = new HashMap<>();
        Set<UUID> serving = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            HandsLedger.Company company = ledger.companyOf(player.getUUID()).orElse(null);
            LoadedServerShip ship = company == null || company.ship == 0 ? null : served(level, player, company);
            if (ship != null) {
                ShipHands crew = CREWS.computeIfAbsent(player.getUUID(), ShipHands::new);
                serving.add(player.getUUID());
                int most = Math.max(0, limit(player) - aboard.getOrDefault(ship.getId(), 0));
                crew.tick(player, ship, company, most);
                aboard.merge(ship.getId(), Math.min(most, company.hands.size()), Integer::sum);
            }
        }
        CREWS.values().removeIf(crew -> {
            if (!serving.contains(crew.captain) && crew.deck != null) {
                crew.ashore();
            }
            // Le dernier est mort ou débarqué : le navire retrouve toute son allure.
            boolean over = ledger.companyOf(crew.captain).isEmpty();
            if (over && crew.ship != null) {
                crew.helm.handOver();
            }
            return over;
        });
    }

    /** Son navire, s'il est assez près pour qu'on y travaille. */
    private static LoadedServerShip served(ServerLevel level, ServerPlayer player, HandsLedger.Company company) {
        CrewLedger crews = CrewLedger.of(level.getServer());
        // Coulé, ou pris par un autre : ils ont nagé jusqu'à terre.
        boolean kept = !crews.isWreck(company.ship) && crews.masterOf(company.ship)
            .filter(master -> master.equals(player.getUUID()) || crews.roster().together(master, player.getUUID())).isPresent();
        if (!kept) {
            company.ship = 0;
            HandsLedger.of(level.getServer()).setDirty();
            player.sendSystemMessage(Component.literal("Vos marins ont gagné la terre. Ils vous rejoindront dès que vous "
                + "prendrez une barre.").withStyle(ChatFormatting.GRAY));
            return null;
        }
        LoadedServerShip ship = Voyages.loaded(level, company.ship).orElse(null);
        return ship != null && !player.isRemoved() && ShipBlocks.awake(level, ship)
            && distance(player, ship) < LEASH ? ship : null;
    }

    private static double distance(ServerPlayer player, LoadedServerShip ship) {
        return Goods.distance(ship.getWorldAABB(), player.blockPosition());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        CREWS.clear(); // en solo la JVM survit au monde
    }

    /** Combien de marins ce joueur peut faire travailler, selon les compagnons connectés. */
    static int limit(ServerPlayer player) {
        MinecraftServer server = player.server;
        long mates = CrewLedger.of(server).roster().of(player.getUUID()).map(Crew::members).stream().flatMap(List::stream)
            .filter(one -> server.getPlayerList().getPlayer(one) != null).count();
        return Duty.working(HandsSettings.MOST.get(), (int) Math.max(1, mates));
    }

    /** Ce joueur vient de prendre cette barre : ses marins le suivent, et celui qui la tenait la lâche. */
    public static void follow(ServerPlayer player, long ship) {
        CREWS.values().stream().filter(crew -> crew.ship != null && crew.ship.getId() == ship)
            .forEach(crew -> crew.helm.handOver());
        HandsLedger ledger = HandsLedger.of(player.server);
        ledger.companyOf(player.getUUID()).ifPresent(company -> {
            company.ship = ship;
            ledger.setDirty();
        });
    }

    static Optional<ShipHands> serving(ServerPlayer player) {
        return Optional.ofNullable(CREWS.get(player.getUUID())).filter(crew -> crew.deck != null && !crew.bodies.isEmpty());
    }

    /** Vrai là où l'on ne se bat pas entre joueurs. */
    static boolean sheltered(ShipDeck deck) {
        return HavenGuard.docked(deck.level, deck.ship);
    }

    // ------------------------------------------------------------------ engager

    static int fee(Duty duty) {
        return duty.fee() * HandsSettings.FEE.get() / 100;
    }

    /** Pourquoi il ne peut plus engager, ou vide s'il le peut. */
    static Optional<String> full(ServerPlayer player) {
        int most = HandsSettings.MOST.get();
        return HandsLedger.of(player.server).handsOf(player.getUUID()).size() < most ? Optional.empty()
            : Optional.of(most == 0 ? "Personne ne cherche à s'embarquer, par ici."
                : "Vous avez déjà vos " + most + " marins. Débarquez-en un d'abord.");
    }

    public static Muster.Recruit candidate(ServerPlayer player, Duty duty) {
        return Muster.draw(duty, HandsLedger.of(player.server).handsOf(player.getUUID()).stream().map(Hand::name)
            .collect(Collectors.toSet()), new Random(player.getRandom().nextLong()));
    }

    /** @param free sans payer, pour un essai */
    public static Outcome enlist(ServerPlayer player, Muster.Recruit recruit, boolean free) {
        Optional<String> full = full(player);
        if (full.isPresent()) {
            return Ports.no(full.get());
        }
        int fee = free ? 0 : fee(recruit.duty());
        if (fee > 0 && !Goods.charge(player, fee)) {
            return Ports.no("La prime est de " + fee + " doublons, et vous en avez " + Goods.purse(player) + " sur vous.");
        }
        HandsLedger ledger = HandsLedger.of(player.server);
        ledger.enlist(player.getUUID(), Hand.of(recruit));
        HandsLedger.Company company = ledger.companyOf(player.getUUID()).orElseThrow();
        if (company.ship == 0) {
            company.ship = own(player).map(LoadedServerShip::getId).orElse(0L);
        }
        Waterline.LOGGER.info("marins : {} engage {}", player.getScoreboardName(), recruit.title());
        return Ports.yes(recruit.name() + (company.ship != 0 ? " monte à bord."
            : " vous attend. Il montera à bord dès que vous prendrez une barre."));
    }

    /** Le navire dont il est maître, tout près. */
    private static Optional<LoadedServerShip> own(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        CrewLedger crews = CrewLedger.of(player.server);
        String dimension = VSGameUtilsKt.getDimensionId(level);
        return VSGameUtilsKt.getShipObjectWorld(level).getLoadedShips().stream()
            .filter(ship -> dimension.equals(ship.getChunkClaimDimension()) && !crews.isWreck(ship.getId())
                && crews.masterOf(ship.getId()).filter(player.getUUID()::equals).isPresent())
            .filter(ship -> distance(player, ship) < HAIL)
            .min(Comparator.comparingDouble(ship -> distance(player, ship)));
    }

    public static Outcome discharge(ServerPlayer player, UUID hand) {
        return HandsLedger.of(player.server).discharge(player.getUUID(), hand)
            .map(gone -> Ports.yes(gone.name() + " fait son sac et s'en va."))
            .orElseGet(() -> Ports.no("Ce marin n'est plus à votre service."));
    }

    /** Mort au combat : il ne revient pas. */
    static void lost(Shipmate body, DamageSource source) {
        MinecraftServer server = body.getServer();
        HandsLedger.of(server).discharge(body.captain(), body.hand().id);
        ServerPlayer captain = server.getPlayerList().getPlayer(body.captain());
        if (captain != null) {
            captain.sendSystemMessage(Component.literal(body.hand().title() + ", est mort"
                + (body.attire().woman() ? "e" : "") + " à bord.").withStyle(ChatFormatting.RED));
        }
        Waterline.LOGGER.info("marins : {} est perdu ({})", body.hand().title(), source.getMsgId());
    }

    // ------------------------------------------------------------------ dire

    /** Un marin, tel que l'écran de l'équipage le montre. */
    public record Line(UUID id, String name, String trade, String doing) {}

    public static List<Line> roll(ServerPlayer player) {
        ShipHands crew = serving(player).orElse(null);
        int most = limit(player);
        List<Hand> hands = HandsLedger.of(player.server).handsOf(player.getUUID());
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < hands.size(); i++) {
            Hand hand = hands.get(i);
            Shipmate body = crew == null ? null : crew.bodies.get(hand.id);
            String doing = body != null ? body.doing : i >= most ? "se repose : vous avez du monde" : "vous attend";
            lines.add(new Line(hand.id, hand.name, hand.trade(), doing));
        }
        return lines;
    }
}

package fr.gabinsimond.waterline.mc.repute;

import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.crew.CrewRoster;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.repute.Quarrels;
import fr.gabinsimond.waterline.core.repute.Repute;
import fr.gabinsimond.waterline.core.repute.Standing;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.net.ReputeMark;
import fr.gabinsimond.waterline.mc.net.ReputeView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.sea.Voyages;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La réputation : ce qu'on fait aux autres donne un nom, et le monde répond à ce nom. {@link Repute} compte ; ici, on
 * relie, on annonce et on montre.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Reputation {

    private static final Quarrels QUARRELS = new Quarrels();

    private Reputation() {}

    // ------------------------------------------------------------------ lire

    public static Standing of(ServerPlayer player) {
        return of(player.server, player.getUUID());
    }

    /** Même absent. */
    public static Standing of(MinecraftServer server, UUID player) {
        return ReputeSettings.ACTIVE.get() ? ReputeLedger.of(server).peek(player).standing() : Standing.LIBRE;
    }

    /** Le nom que porte un navire : celui du pire de ses passagers. Cacher un fuyard à bord se paie. */
    public static Standing aboard(ServerLevel level, long ship) {
        Standing worst = null;
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && Voyages.under(player).filter(deck -> deck.getId() == ship).isPresent()) {
                Standing one = of(player);
                worst = worst == null || one.compareTo(worst) < 0 ? one : worst;
            }
        }
        return worst == null ? Standing.LIBRE : worst;
    }

    /** Le geste de ce port envers ce joueur, en pour cent. */
    public static int favour(ServerPlayer player, Harbour port) {
        return of(player).favour(port, ReputeSettings.FAVOUR.get());
    }

    // ------------------------------------------------------------------ compter

    /** Ce joueur et ses compagnons présents ont fait ceci : l'équipage partage le nom comme la prise. */
    public static void act(ServerPlayer hero, Act act) {
        Seasons.party(hero).forEach(one -> alone(one, act));
    }

    /** Ce joueur a fait ceci, seul. */
    public static void alone(ServerPlayer player, Act act) {
        count(player, act, null);
    }

    private static void count(ServerPlayer player, Act act, UUID victim) {
        if (!ReputeSettings.ACTIVE.get()) {
            return;
        }
        ReputeLedger ledger = ReputeLedger.of(player.server);
        Repute repute = ledger.of(player.getUUID());
        Standing before = repute.standing();
        long now = System.currentTimeMillis();
        int pace = ReputeSettings.PACE.get();
        int change = victim == null ? repute.act(act, pace, now) : repute.against(victim, act, pace, now);
        if (change == 0) {
            return;
        }
        ledger.setDirty();
        Waterline.LOGGER.info("réputation : {} {} ({}), {}", player.getScoreboardName(), signed(change), act.title(),
            repute.score());
        // Les petits gestes se lisent dans l'écran : ils ne méritent pas une ligne chacun.
        if (Math.abs(change) >= 5) {
            player.sendSystemMessage(Component.literal(act.title() + " : réputation " + signed(change) + ".")
                .withStyle(ChatFormatting.GRAY));
        }
        renamed(player, before, repute.standing());
    }

    private static String signed(int change) {
        return (change > 0 ? "+" : "") + change;
    }

    private static void renamed(ServerPlayer player, Standing before, Standing now) {
        if (now != before) {
            player.sendSystemMessage(Component.literal(now == Standing.LIBRE ? "On vous dit de nouveau marin libre. "
                : "On vous appelle désormais « " + now.title() + " ». ").withStyle(style -> style.withColor(colour(now)))
                .append(Component.literal("Détail : /reputation").withStyle(ChatFormatting.GRAY)));
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.8f, now.wanted() ? 0.6f : 1.2f);
            player.refreshDisplayName();
            WaterlineNetwork.showAround(player, mark(player));
        }
        show(player, "", false);
    }

    /** Un opérateur corrige une injustice, ou prépare un événement. */
    public static Outcome set(ServerPlayer player, int score) {
        return decide(player, Act.ORDRE, score);
    }

    private static Outcome decide(ServerPlayer player, Act why, int score) {
        ReputeLedger ledger = ReputeLedger.of(player.server);
        Repute repute = ledger.of(player.getUUID());
        Standing before = repute.standing();
        repute.set(why, score, System.currentTimeMillis());
        ledger.setDirty();
        renamed(player, before, repute.standing());
        return Ports.yes(player.getScoreboardName() + " : réputation " + repute.score() + ", "
            + repute.standing().title() + ".");
    }

    /** Fort-Galet efface une ardoise contre des doublons : on sort toujours du crime, même seul. */
    public static Outcome pardon(ServerPlayer player) {
        int debt = ReputeLedger.of(player.server).peek(player.getUUID()).debt();
        if (!ReputeSettings.ACTIVE.get() || debt == 0) {
            return Ports.no("Personne ne vous recherche.");
        }
        if (Ports.nearby(player).filter(port -> port == Harbour.GALET).isEmpty()) {
            return Ports.no("La grâce s'achète au tableau de " + Harbour.GALET.title() + ".");
        }
        int price = debt * ReputeSettings.PARDON.get();
        if (!Goods.charge(player, price)) {
            return Ports.no("Il faut " + price + " doublons, vous en avez " + Goods.purse(player) + ".");
        }
        decide(player, Act.GRACE, 0);
        Waterline.LOGGER.info("réputation : {} achète sa grâce, {} doublons", player.getScoreboardName(), price);
        return Ports.yes("Grâce accordée pour " + price + " doublons. Fort-Galet a la mémoire courte.");
    }

    // ------------------------------------------------------------------ les autres joueurs

    /** Un boulet a touché le navire de quelqu'un. */
    public static void fired(ServerLevel level, long ship, UUID gunner) {
        CrewLedger.of(level.getServer()).masterOf(ship)
            .ifPresent(master -> QUARRELS.blow(gunner, master, level.getGameTime()));
    }

    /** Ce joueur a coulé le navire d'un autre. L'équipage présent en répond. */
    public static void sank(ServerPlayer winner, UUID master) {
        Act act = judge(winner, master);
        if (act != null) {
            Seasons.party(winner).forEach(one -> count(one, act, master));
        }
    }

    private static Act judge(ServerPlayer winner, UUID victim) {
        MinecraftServer server = winner.server;
        CrewRoster roster = CrewLedger.of(server).roster();
        Crew ours = roster.of(winner.getUUID()).orElse(null);
        Crew theirs = roster.of(victim).orElse(null);
        boolean war = ours != null && theirs != null
            && IsleLedger.of(server).conquest().atWar(ours.id(), theirs.id());
        return Repute.judge(of(winner), of(server, victim),
            QUARRELS.started(victim, winner.getUUID(), server.overworld().getGameTime()), war).orElse(null);
    }

    @SubscribeEvent
    public static void onBlow(LivingDamageEvent event) {
        if (event.getAmount() > 0 && event.getEntity() instanceof ServerPlayer victim
                && event.getSource().getEntity() instanceof ServerPlayer from) {
            QUARRELS.blow(from.getUUID(), victim.getUUID(), victim.server.overworld().getGameTime());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer fallen && fallen.getKillCredit() instanceof ServerPlayer winner
                && winner != fallen
                && !CrewLedger.of(fallen.server).roster().together(winner.getUUID(), fallen.getUUID())
                && !HavenGuard.inHaven(fallen.serverLevel(), fallen.blockPosition())) {
            Act act = judge(winner, fallen.getUUID());
            if (act != null) {
                count(winner, act, fallen.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        QUARRELS.clear();
    }

    // ------------------------------------------------------------------ montrer

    public static int colour(Standing standing) {
        return standing.wanted() ? 0xFF7A5C : standing.honoured() ? 0x8CC4F2 : 0xAAAAAA;
    }

    /** Ce qui suit le nom d'un joueur dans la discussion : son rang, puis ce qu'on dit de lui. */
    public static MutableComponent after(ServerPlayer player, String rank) {
        Standing standing = ReputeSettings.TITLES.get() ? of(player) : Standing.LIBRE;
        return Component.literal(standing.after(rank)).withStyle(style -> style.withColor(colour(standing)));
    }

    public static void show(ServerPlayer player, String message, boolean open) {
        Repute repute = ReputeLedger.of(player.server).peek(player.getUUID());
        long now = System.currentTimeMillis();
        List<ReputeView.Line> lines = repute.lines().stream()
            .map(line -> new ReputeView.Line(line.act().title(), line.change(), (int) ((now - line.at()) / 60_000))).toList();
        int price = ReputeSettings.ACTIVE.get() ? repute.debt() * ReputeSettings.PARDON.get() : 0;
        boolean here = price > 0 && Goods.purse(player) >= price
            && Ports.nearby(player).filter(port -> port == Harbour.GALET).isPresent();
        WaterlineNetwork.show(player, new ReputeView(repute.score(), lines, ReputeSettings.FAVOUR.get(), price, here,
            !message.isEmpty() || ReputeSettings.ACTIVE.get() ? message : "La réputation est coupée sur ce serveur.", open));
    }

    private static ReputeMark mark(ServerPlayer player) {
        return new ReputeMark(player.getUUID(), ReputeSettings.TITLES.get() ? of(player) : Standing.LIBRE);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WaterlineNetwork.showAround(player, mark(player));
        }
    }

    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer seen && event.getEntity() instanceof ServerPlayer viewer) {
            WaterlineNetwork.show(viewer, mark(seen));
        }
    }
}

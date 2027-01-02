package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.core.season.Career;
import fr.gabinsimond.waterline.core.season.Career.Page;
import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.season.Rank;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.IsleLedger;
import fr.gabinsimond.waterline.mc.net.FineryView;
import fr.gabinsimond.waterline.mc.net.RankView;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.Ports;
import fr.gabinsimond.waterline.mc.port.Ports.Outcome;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.tally.Tallies;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le rang de saison : ce qu'on fait en mer donne de l'expérience, l'expérience un rang, le rang de la
 * décoration. {@link Career} compte ; ici, on relie, on annonce et on donne.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Seasons {

    /** Un compagnon à cette distance a pris part à ce qui vient d'arriver. */
    private static final double TOGETHER = 160;

    /** Autour des eaux d'une île, on est encore de la bataille. */
    private static final double SHORE = 64;

    private Seasons() {}

    private static int season(MinecraftServer server) {
        return IsleLedger.of(server).conquest().season();
    }

    // ------------------------------------------------------------------ gagner

    /** Ce joueur a réussi ceci, seul. */
    public static void award(ServerPlayer player, Deed deed, int worth) {
        award(player, deed, worth, season(player.server));
    }

    /** Ce joueur et ses compagnons présents ont réussi ceci. Chacun gagne autant : on ne se dispute rien. */
    public static void share(ServerPlayer hero, Deed deed) {
        party(hero).forEach(one -> award(one, deed, deed.worth()));
    }

    /** Ce joueur, puis ceux de son équipage qui sont avec lui. */
    public static List<ServerPlayer> party(ServerPlayer hero) {
        CrewLedger crews = CrewLedger.of(hero.server);
        List<ServerPlayer> party = new ArrayList<>(List.of(hero));
        for (ServerPlayer mate : hero.serverLevel().players()) {
            if (mate != hero && !mate.isSpectator() && mate.distanceTo(hero) < TOGETHER
                    && crews.roster().of(mate.getUUID()).equals(crews.roster().of(hero.getUUID()))
                    && crews.roster().of(mate.getUUID()).isPresent()) {
                party.add(mate);
            }
        }
        return party;
    }

    /** Une île prise, gagnée ou gardée : à tous ceux de l'équipage qui y étaient. */
    public static void feat(MinecraftServer server, Conquest.Feat feat) {
        IsleLedger ledger = IsleLedger.of(server);
        Isle isle = ledger.conquest().isle(feat.isle()).orElse(null);
        var mast = ledger.mastOf(feat.isle()).orElse(null);
        if (isle == null || mast == null) {
            return;
        }
        CrewLedger crews = CrewLedger.of(server);
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (!player.isSpectator() && player.level().dimension() == mast.dimension()
                    && Math.hypot(player.getX() - isle.x(), player.getZ() - isle.z()) < isle.waters() + SHORE
                    && crews.roster().of(player.getUUID()).filter(crew -> crew.id() == feat.crew()).isPresent()) {
                award(player, feat.deed(), feat.deed().worth(), feat.season());
            }
        }
    }

    private static void award(ServerPlayer player, Deed deed, int worth, int season) {
        if (worth > 0) {
            Tallies.did(player, deed); // ce qu'on a fait compte, même quand ça ne rapporte plus rien aujourd'hui
        }
        if (!SeasonSettings.ACTIVE.get()) {
            return;
        }
        SeasonLedger ledger = SeasonLedger.of(player.server);
        Career career = ledger.of(player.getUUID());
        Rank before = career.page(season).best();
        // Le rythme du serveur ne fait jamais disparaître un gain.
        int due = Math.max(1, worth * SeasonSettings.PACE.get() / 100);
        int gain = worth <= 0 ? 0 : career.earn(season, deed, due, System.currentTimeMillis());
        if (gain == 0) {
            return;
        }
        ledger.setDirty();
        Waterline.LOGGER.info("rang : {} gagne {} ({}), {} en saison {}", player.getScoreboardName(), gain,
            deed.title(), career.page(season).experience(), season);
        player.displayClientMessage(Component.literal(deed.title() + " : +" + gain + " d'expérience")
            .withStyle(ChatFormatting.GOLD), true);
        promoted(player, before, career.page(season).best(), season);
    }

    /** Un opérateur donne de l'expérience : pour un événement, ou pour réparer une perte. */
    public static Outcome grant(ServerPlayer player, int experience) {
        SeasonLedger ledger = SeasonLedger.of(player.server);
        Career career = ledger.of(player.getUUID());
        int season = season(player.server);
        Rank before = career.page(season).best();
        career.add(season, experience);
        ledger.setDirty();
        promoted(player, before, career.page(season).best(), season);
        return Ports.yes(player.getScoreboardName() + " : " + career.page(season).experience()
            + " d'expérience, " + career.page(season).best().title() + ".");
    }

    private static void promoted(ServerPlayer player, Rank before, Rank now, int season) {
        if (now.compareTo(before) <= 0) {
            return;
        }
        player.refreshDisplayName();
        String won = Arrays.stream(Reward.values())
            .filter(one -> one.earned(now, false) && !one.earned(before, false))
            .map(Reward::title).collect(Collectors.joining(", "));
        player.sendSystemMessage(Component.literal("Vous voilà " + now.title() + " ! À vous : " + won + ". ")
            .withStyle(ChatFormatting.GOLD).append(open()));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.7f, 1);
        if (now == Rank.LEGENDE) {
            player.server.getPlayerList().broadcastSystemMessage(Component.literal(player.getScoreboardName()
                + " est une Légende de la saison " + season + ".").withStyle(ChatFormatting.GOLD), false);
            RankReport.legend(player, season);
        }
        show(player, "", false);
    }

    private static Component open() {
        return Component.literal("[Voir]").withStyle(style -> style.withColor(ChatFormatting.GOLD).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/rang")));
    }

    // ------------------------------------------------------------------ d'une saison à l'autre

    /**
     * Une saison vient de finir.
     *
     * @param king l'équipage couronné, ou zéro
     */
    public static void closed(MinecraftServer server, int king) {
        SeasonLedger ledger = SeasonLedger.of(server);
        int over = season(server) - 1;
        CrewLedger.of(server).roster().byId(king).map(Crew::members).orElse(List.of())
            .forEach(sailor -> ledger.of(sailor).king(over, true));
        ledger.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Page page = ledger.of(player.getUUID()).page(over);
            if (page.experience() > 0 || page.king()) {
                player.sendSystemMessage(Component.literal("Vous finissez la saison " + over + " "
                    + page.best().title() + (page.king() ? ", avec le pavillon du roi" : "")
                    + ". Vos pièces restent à vous, et chacun repart Mousse. ")
                    .withStyle(ChatFormatting.GRAY).append(open()));
            }
        }
        refresh(server);
    }

    /** Le couronnement était une erreur : la saison en cours est de nouveau celle-ci. */
    public static void resumed(MinecraftServer server) {
        SeasonLedger ledger = SeasonLedger.of(server);
        int season = season(server);
        ledger.all().stream().filter(career -> career.page(season).king())
            .forEach(career -> career.king(season, false));
        ledger.setDirty();
        refresh(server);
    }

    private static void refresh(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(player -> {
            player.refreshDisplayName();
            show(player, "", false);
        });
    }

    // ------------------------------------------------------------------ les pièces

    public static Outcome take(ServerPlayer player, int season, Reward reward) {
        if (reward.kind() == Reward.Kind.ITEM) {
            return hand(player, season, reward);
        }
        if (reward.kind() != Reward.Kind.FLAG || !SeasonLedger.of(player.server).of(player.getUUID())
                .owns(season, reward)) {
            return Ports.no("Vous n'avez pas gagné ce pavillon.");
        }
        ItemStack flag = SeasonFlags.stack(season, reward, player.getScoreboardName());
        // Perdu ou volé, il se redemande ; on n'en remplit pas un coffre pour autant.
        if (player.getInventory().contains(flag)) {
            return Ports.no("Vous l'avez déjà sur vous.");
        }
        Goods.give(player, flag);
        return Ports.yes("À hisser où vous voulez. Perdu ? Redemandez-le.");
    }

    /** Un objet, remis une fois. Après, c'est au joueur d'y veiller. */
    private static Outcome hand(ServerPlayer player, int season, Reward reward) {
        SeasonLedger ledger = SeasonLedger.of(player.server);
        Career career = ledger.of(player.getUUID());
        if (!career.owns(season, reward)) {
            return Ports.no("Vous n'avez pas gagné cet objet.");
        }
        if (!career.take(season, reward)) {
            return Ports.no("Déjà remis : un objet ne se redonne pas.");
        }
        ledger.setDirty();
        Goods.give(player, Gifts.stack(season, reward, player.getScoreboardName()));
        return Ports.yes("Il est dans votre sac. Gardez-le bien : perdu, il ne se redonne pas.");
    }

    public static Outcome wear(ServerPlayer player, int season, Reward reward) {
        SeasonLedger ledger = SeasonLedger.of(player.server);
        if (reward.kind() == Reward.Kind.LIVERY) {
            return ledger.of(player.getUUID()).owns(season, reward) ? Liveries.dress(player, new Worn(season, reward))
                : Ports.no("Vous n'avez pas gagné cette pièce.");
        }
        if (!ledger.of(player.getUUID()).wear(season, reward)) {
            return Ports.no("Vous n'avez pas gagné cette pièce.");
        }
        ledger.setDirty();
        WaterlineNetwork.showAround(player, finery(player));
        return Ports.yes(switch (reward.kind()) {
            case OUTFIT -> "Elle se porte par-dessus l'armure, et n'y change rien.";
            case COAT -> "Il est sur vos épaules.";
            default -> "Il vous suit.";
        });
    }

    public static Outcome stow(ServerPlayer player, Reward.Kind kind) {
        if (kind == Reward.Kind.LIVERY) {
            return Liveries.undress(player);
        }
        SeasonLedger ledger = SeasonLedger.of(player.server);
        ledger.of(player.getUUID()).stow(kind);
        ledger.setDirty();
        WaterlineNetwork.showAround(player, finery(player));
        return Ports.yes("Rangé. À reprendre quand vous voulez.");
    }

    private static FineryView finery(ServerPlayer player) {
        return new FineryView(player.getUUID(), SeasonLedger.of(player.server).of(player.getUUID()).worn());
    }

    // ------------------------------------------------------------------ montrer

    /** Les saisons d'un joueur, la courante comprise, dans l'ordre. */
    public static void show(ServerPlayer player, String message, boolean open) {
        Career career = SeasonLedger.of(player.server).of(player.getUUID());
        int now = season(player.server);
        List<RankView.Leaf> leaves = new ArrayList<>();
        career.pages().forEach((season, page) -> {
            if (season != now) {
                leaves.add(new RankView.Leaf(season, page));
            }
        });
        leaves.add(new RankView.Leaf(now, career.page(now)));
        leaves.sort(Comparator.comparingInt(RankView.Leaf::season));
        List<Worn> worn = new ArrayList<>(career.worn());
        Liveries.aboard(player).ifPresent(worn::add);
        WaterlineNetwork.show(player, new RankView(now, leaves, worn, message, open));
    }

    /** Les noms de ce qu'un joueur possède, pour compléter une commande. */
    public static List<String> owned(ServerPlayer player, Predicate<Reward.Kind> kind) {
        Career career = SeasonLedger.of(player.server).of(player.getUUID());
        return Arrays.stream(Reward.values()).filter(one -> kind.test(one.kind())
            && career.pages().keySet().stream().anyMatch(season -> career.owns(season, one)))
            .map(Reward::id).toList();
    }

    /** La dernière saison où ce joueur a gagné cette pièce, ou la saison en cours. */
    public static int latest(ServerPlayer player, Reward reward) {
        Career career = SeasonLedger.of(player.server).of(player.getUUID());
        return career.pages().keySet().stream().filter(season -> career.owns(season, reward))
            .reduce((first, last) -> last).orElse(season(player.server));
    }

    @SubscribeEvent
    public static void onName(PlayerEvent.NameFormat event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Le jeu demande parfois un nom avant que le monde soit prêt.
            if (player.server.overworld() == null) {
                return;
            }
            Rank rank = SeasonLedger.of(player.server).of(player.getUUID()).page(season(player.server)).best();
            event.setDisplayname(event.getDisplayname().copy().append(Reputation.after(player,
                rank == Rank.MOUSSE || !SeasonSettings.TITLES.get() ? "" : rank.title().toLowerCase(Locale.FRENCH))));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WaterlineNetwork.showAround(player, finery(player));
            Liveries.greet(player);
        }
    }

    /** Qui entre dans le champ de vue apprend ce que l'autre porte. */
    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer seen && event.getEntity() instanceof ServerPlayer viewer) {
            WaterlineNetwork.show(viewer, finery(seen));
        }
    }
}

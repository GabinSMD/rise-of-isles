package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.repute.Act;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.quest.Quests;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.season.Seasons;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3dc;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Ce que tous les combats contre un monstre ont en commun, autour d'un navire de joueur : quand ils commencent, quand
 * ils n'ont plus de raison d'être, la barre de vie, et ce que gagnent ceux qui l'emportent.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
abstract class SeaFight {

    /** Pourquoi le monstre s'en va sans avoir été vaincu. */
    enum Farewell { SUNK, PORT, SHALLOW, BORED }

    /** Un navire que rien ne protège, assez loin des ports, sans autre monstre après lui. */
    record Quarry(ServerLevel level, LoadedServerShip ship, Archipelago world, Vector3dc at) {

        /** Assez de fond sur tout un cercle. */
        boolean deep(double reach, int depth) {
            for (int quarter = 0; quarter < 8; quarter++) {
                double way = quarter * Math.PI / 4;
                if (world.sounding(Mth.floor(at.x() + reach * Math.sin(way)), Mth.floor(at.z() - reach * Math.cos(way)))
                        < depth) {
                    return false;
                }
            }
            return world.sounding(Mth.floor(at.x()), Mth.floor(at.z())) >= Pilot.DRAUGHT;
        }
    }

    private static final List<SeaFight> FIGHTS = new ArrayList<>();

    /** Tout le monde à l'eau ou reparti : il attend un peu, puis s'en va. */
    private static final int LONELY = 20 * 20;
    private static final double NEARBY = 45;
    /** Le temps de disparaître, une fois tout fini. */
    private static final int CURTAIN = 100;

    protected final ServerLevel level;
    protected final long ship;
    protected final Archipelago world;
    protected final RandomSource dice;
    protected final long born;
    protected final ServerBossEvent bar;
    private final Set<UUID> hunters = new LinkedHashSet<>();
    protected Set<ServerPlayer> crew;
    /** Quand a commencé le temps du combat où l'on est. */
    protected long since;
    private long lastSeen;
    private boolean over;

    protected SeaFight(Quarry quarry, Component name, BossEvent.BossBarColor colour) {
        level = quarry.level();
        ship = quarry.ship().getId();
        world = quarry.world();
        dice = level.getRandom();
        born = since = lastSeen = level.getGameTime();
        bar = new ServerBossEvent(name, colour, BossEvent.BossBarOverlay.NOTCHED_10);
        crew = aboard();
    }

    // ------------------------------------------------------------------ ce que chacun fait à sa façon

    /** Un tour de jeu du combat. */
    abstract void play(LoadedServerShip hull, long now, long spent);

    /** Ce qui lui reste de vie, de 0 à 1. */
    abstract double strength();

    /** D'où viennent ses cris. */
    abstract Vec3 heart();

    /** Ses membres rentrent dans l'eau. Ils disparaîtront ensuite. */
    abstract void sink(boolean slain);

    /** Retire ce qui reste de lui. */
    abstract void clear();

    abstract Foe foe();

    /** « le kraken » : le sujet de ce qu'on raconte de lui. */
    abstract String title();

    abstract String farewell(Farewell why);

    /** Ce que dit {@code /mer} de lui. */
    abstract String describe();

    abstract int bounty();

    abstract int crates();

    /** Ce que vaut sa défaite pour le rang de saison. */
    int worth() {
        return Deed.MONSTRE.worth();
    }

    /** Rend sa liberté au navire. */
    void free(LoadedServerShip hull) {}

    /** Un joueur a touché l'un de ses morceaux. */
    void wounded(Beast beast, Player player) {
        hit(player);
    }

    // ------------------------------------------------------------------ commencer

    static Optional<Quarry> quarry(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        LoadedServerShip ship = Voyages.under(player).orElse(null);
        if (world == null || ship == null || FIGHTS.stream().anyMatch(one -> one.ship == ship.getId())
                || SeaLedger.of(level.getServer()).voyager(ship.getId()).filter(Voyager::sails).isPresent()
                || CrewLedger.of(level.getServer()).isWreck(ship.getId()) || HavenGuard.docked(level, ship)) {
            return Optional.empty();
        }
        Vector3dc at = ship.getTransform().getPositionInWorld();
        return Voyages.awayFromPorts(level, at.x(), at.z()) ? Optional.of(new Quarry(level, ship, world, at))
            : Optional.empty();
    }

    protected final void start(LoadedServerShip hull, String news) {
        FIGHTS.add(this);
        hail(hull, news, ChatFormatting.DARK_AQUA);
    }

    // ------------------------------------------------------------------ durer

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.level instanceof ServerLevel level
                && level.dimension() == Level.OVERWORLD) {
            FIGHTS.removeIf(one -> one.tick());
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        FIGHTS.clear();
    }

    /** Les renvoie tous, sur ordre. */
    static void calm() {
        List.copyOf(FIGHTS).forEach(one -> one.retreat(one.farewell(Farewell.BORED)));
    }

    /** Vrai si un monstre en a après le navire de ce joueur, ou finit de disparaître. */
    static boolean around(ServerPlayer player) {
        return FIGHTS.stream().anyMatch(one -> one.heart().distanceTo(player.position()) < Voyages.SIGHT);
    }

    static List<String> describe(ServerPlayer player) {
        return FIGHTS.stream().filter(one -> !one.over && one.heart().distanceTo(player.position()) < Voyages.SIGHT)
            .map(SeaFight::describe).toList();
    }

    /** Rend vrai quand il n'en reste rien. */
    private boolean tick() {
        long now = level.getGameTime();
        if (over) {
            if (now - since > CURTAIN) {
                clear();
                bar.removeAllPlayers();
                return true;
            }
            return false;
        }
        LoadedServerShip hull = Voyages.loaded(level, ship).orElse(null);
        if (hull == null) {
            retreat(null);
            return false;
        }
        if (now % 20 == 0 && !worthwhile(hull, now)) {
            return false;
        }
        bar.setProgress((float) Mth.clamp(strength(), 0, 1));
        play(hull, now, now - since);
        return false;
    }

    /** Une fois par seconde : y a-t-il encore quelqu'un à noyer ? */
    private boolean worthwhile(LoadedServerShip hull, long now) {
        crew = aboard();
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceTo(heart()) < 120) {
                bar.addPlayer(player);
            } else {
                bar.removePlayer(player);
            }
        }
        Vector3dc at = hull.getTransform().getPositionInWorld();
        boolean near = level.players().stream().anyMatch(player -> player.isAlive() && !player.isSpectator()
            && Math.hypot(player.getX() - at.x(), player.getZ() - at.z()) < NEARBY);
        if (near) {
            lastSeen = now;
        }
        if (CrewLedger.of(level.getServer()).isWreck(ship)) {
            retreat(farewell(Farewell.SUNK));
        } else if (now - lastSeen > LONELY) {
            retreat(null);
        } else if (!Voyages.awayFromPorts(level, at.x(), at.z()) || HavenGuard.docked(level, hull)) {
            retreat(farewell(Farewell.PORT));
        } else if (world.sounding(Mth.floor(at.x()), Mth.floor(at.z())) < Pilot.DRAUGHT) {
            retreat(farewell(Farewell.SHALLOW));
        } else if (now - born > SeaSettings.FIGHT_MINUTES.get() * 1200L) {
            retreat(farewell(Farewell.BORED));
        }
        return !over;
    }

    protected final Set<ServerPlayer> aboard() {
        return level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()
            && Voyages.under(player).filter(deck -> deck.getId() == ship).isPresent()).collect(Collectors.toSet());
    }

    protected final boolean over() {
        return over;
    }

    // ------------------------------------------------------------------ finir

    protected final void hit(Player player) {
        if (!over) {
            hunters.add(player.getUUID());
        }
    }

    protected final void slain(Player last) {
        if (over) {
            return;
        }
        end(true);
        bar.setProgress(0);
        List<ServerPlayer> winners = reward(level, hunters, bounty(), worth());
        Set<ServerPlayer> present = new LinkedHashSet<>(winners);
        present.addAll(aboard());
        present.forEach(player -> Quests.defeated(player, foe()));
        Voyages.loaded(level, ship).ifPresent(this::spoils);
        boast(level, winners, last, title());
        Waterline.LOGGER.info("mer : {} vaincu en {} secondes", title(), (level.getGameTime() - born) / 20);
    }

    /** Ce qu'il avait avalé remonte autour du navire. */
    private void spoils(LoadedServerShip hull) {
        Vector3dc at = hull.getTransform().getPositionInWorld();
        Commodity[] all = Commodity.values();
        for (int i = 0; i < crates(); i++) {
            Voyages.adrift(level, at.x(), at.z(), 10, Goods.cargo(all[dice.nextInt(all.length)], 1));
        }
        Treasure.map(level, at.x(), at.z()).ifPresent(map -> Voyages.adrift(level, at.x(), at.z(), 10, map));
    }

    /** @param news ce qu'on en dit alentour, ou rien */
    protected final void retreat(String news) {
        if (over) {
            return;
        }
        end(false);
        if (news != null) {
            Voyages.loaded(level, ship).ifPresent(hull -> hail(hull, news, ChatFormatting.GRAY));
        }
    }

    private void end(boolean slain) {
        over = true;
        since = level.getGameTime();
        Voyages.loaded(level, ship).ifPresent(this::free);
        sink(slain);
    }

    /** La même part à chacun de ceux qui l'ont blessé : on ne se dispute rien. */
    static List<ServerPlayer> reward(ServerLevel level, Collection<UUID> hunters, int bounty, int worth) {
        List<ServerPlayer> winners = hunters.stream().distinct()
            .map(id -> level.getServer().getPlayerList().getPlayer(id)).filter(one -> one != null).toList();
        for (ServerPlayer player : winners) {
            Seasons.award(player, Deed.MONSTRE, worth);
            Reputation.alone(player, Act.MONSTRE);
            if (bounty > 0) {
                Goods.pay(player, bounty);
                player.sendSystemMessage(Component.literal("Votre part de la prime : " + bounty + " doublons.")
                    .withStyle(ChatFormatting.GOLD));
            }
        }
        return winners;
    }

    static void boast(ServerLevel level, List<ServerPlayer> winners, Player last, String title) {
        String names = winners.stream().map(one -> one.getGameProfile().getName()).collect(Collectors.joining(", "));
        String news = names + (winners.size() > 1 ? " ont vaincu " : " a vaincu ") + title + ".";
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(news), false);
        HarbourLink.tell("prise", news, last.getUUID(), CrewReport.of(level.getServer(), last.getUUID()));
        Waterline.LOGGER.info("mer : {}", news);
    }

    // ------------------------------------------------------------------ se faire voir et entendre

    protected final void hail(LoadedServerShip hull, String news, ChatFormatting colour) {
        Vector3dc at = hull.getTransform().getPositionInWorld();
        Voyages.hail(level, at.x(), at.z(), news, colour);
    }

    protected final void tell(String news) {
        crew.forEach(player -> player.displayClientMessage(Component.literal(news), true));
    }

    protected final void sound(SoundEvent sound, float volume, float pitch) {
        Vec3 at = heart();
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch);
    }

    protected final void splash(Vec3 at, double wide) {
        puff(ParticleTypes.SPLASH, at.x, level.getSeaLevel() + 0.3, at.z, (int) (60 * wide), wide, 0.3);
        puff(ParticleTypes.CLOUD, at.x, level.getSeaLevel() + 0.5, at.z, (int) (10 * wide), wide, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 3, 0.5f);
    }

    protected final void puff(ParticleOptions what, double x, double y, double z, int count, double wide, double speed) {
        puff(level, what, x, y, z, count, wide, speed);
    }

    /** De loin aussi : le jeu s'arrête sinon à trente-deux blocs. */
    static void puff(ServerLevel level, ParticleOptions what, double x, double y, double z, int count, double wide,
                     double speed) {
        for (ServerPlayer player : level.players()) {
            level.sendParticles(player, what, true, x, y, z, count, wide, 0.1 * wide, wide, speed);
        }
    }

    /** Un cercle au sol, là où le coup va tomber. */
    static void ring(ServerLevel level, ParticleOptions what, Vec3 at, double radius) {
        for (int i = 0; i < 18; i++) {
            double way = i * Math.PI / 9;
            puff(level, what, at.x + radius * Math.sin(way), at.y + 0.25, at.z + radius * Math.cos(way), 1, 0, 0);
        }
    }

    /** La moitié de sa largeur, en blocs. */
    static double halfBeam(LoadedServerShip hull) {
        AABBic box = hull.getShipAABB();
        return box == null ? 4 : Math.min(box.maxX() - box.minX(), box.maxZ() - box.minZ()) / 2.0;
    }
}

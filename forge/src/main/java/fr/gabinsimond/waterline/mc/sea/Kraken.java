package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.sea.Monster;
import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.sea.Tentacle.Posture;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.hands.Scars;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import fr.gabinsimond.waterline.mc.season.Seasons;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Le combat contre le kraken, du premier remous à la dernière bulle.
 *
 * <p>Il alterne deux temps. À l'assaut, ses tentacules sortent le long de la coque : ils s'abattent sur le pont après
 * s'être dressés, ou serrent la coque jusqu'à l'ouvrir à la flottaison. Quand ils sont tranchés, la tête monte par le
 * travers, à portée de canon et d'arc. Trancher un tentacule blesse aussi le corps : un joueur seul, sans canon, peut
 * gagner.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class Kraken {

    /** Où un tentacule s'accroche, dans le repère du navire. */
    record Berth(Vector3d root, BlockPos plank, Vector3d rail, int side) {}

    private enum Act { OMEN, ASSAULT, HEAD, END }

    private static final List<Kraken> FIGHTS = new ArrayList<>();

    private static final int OMEN = 10 * 20;
    /** Sans tête ni tentacule, le temps de souffler entre deux temps. */
    private static final int BREATH = 3 * 20;
    /** Un assaut qui traîne finit quand même : la tête doit se montrer. */
    private static final int ASSAULT = 75 * 20;
    private static final int REARING = 28;
    /** Le tentacule touche le pont tant de tours après être parti. */
    private static final int IMPACT = 5;
    /** Puis il y reste, à portée de sabre. */
    private static final int STUCK = 50;
    private static final double BLAST = 2.8;
    /** De la coque à la racine d'un tentacule, et de la coque à la tête. */
    private static final double CLEAR = 2.9;
    private static final double ABEAM = 24;
    private static final double GRIPPED_SPEED = 1.2;
    /** Ce que pèse un tentacule sur un bord, en mètres de levier. À 0,4, un navire trop haut chavire. */
    private static final double PULL = 0.05;
    /** Tout le monde à l'eau ou reparti : il attend un peu, puis redescend. */
    private static final int LONELY = 20 * 20;
    private static final double NEARBY = 45;
    private static final int DEPTH = 14;
    private static final ParticleOptions SHADOW = new DustParticleOptions(new Vector3f(0.32f, 0.06f, 0.2f), 2.2f);

    private final ServerLevel level;
    private final long ship;
    private final Archipelago world;
    private final RandomSource dice;
    private final long born;
    private final KrakenHead head;
    private final List<KrakenArm> arms = new ArrayList<>();
    private final Map<UUID, Float> hunters = new LinkedHashMap<>();
    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.waterline.kraken"),
        BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private Monster might;
    private Act act = Act.OMEN;
    private long since;
    private long lastSeen;
    private Set<ServerPlayer> crew = Set.of();
    private int beam = 1;
    private boolean spat;

    private Kraken(ServerLevel level, LoadedServerShip ship, Archipelago world, KrakenHead head) {
        this.level = level;
        this.ship = ship.getId();
        this.world = world;
        this.head = head;
        dice = level.getRandom();
        born = since = lastSeen = level.getGameTime();
        crew = aboard();
        might = measure();
        head.kraken = this;
        head.vigour(might.life());
    }

    // ------------------------------------------------------------------ venir

    /** Le kraken s'intéresse au navire de ce joueur. Faux s'il n'en a pas, ou si l'eau manque sous la quille. */
    static boolean rouse(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Archipelago world = ArchipelWorld.of(level.getServer()).orElse(null);
        LoadedServerShip ship = Voyages.under(player).orElse(null);
        if (world == null || ship == null || FIGHTS.stream().anyMatch(one -> one.ship == ship.getId())
                || SeaLedger.of(level.getServer()).voyager(ship.getId()).filter(Voyager::sails).isPresent()
                || CrewLedger.of(level.getServer()).isWreck(ship.getId()) || HavenGuard.docked(level, ship)) {
            return false;
        }
        Vector3dc at = ship.getTransform().getPositionInWorld();
        if (!Voyages.awayFromPorts(level, at.x(), at.z()) || !deep(world, at.x(), at.z())) {
            return false;
        }
        KrakenHead head = SeaRegistry.KRAKEN.get().create(level);
        if (head == null) {
            return false;
        }
        head.moveTo(at.x(), level.getSeaLevel(), at.z(), 0, 0);
        Kraken fight = new Kraken(level, ship, world, head);
        level.addFreshEntity(head);
        FIGHTS.add(fight);
        Voyages.hail(level, at.x(), at.z(), "La mer se tait. Quelque chose de très grand passe sous la coque.",
            ChatFormatting.DARK_AQUA);
        fight.sound(SoundEvents.ELDER_GUARDIAN_AMBIENT, 4, 0.5f);
        Waterline.LOGGER.info("mer : le kraken suit le navire {}, {} de vie, {} tentacules", fight.ship,
            fight.might.life(), fight.might.arms());
        return true;
    }

    /** Assez de fond pour lui, sur tout un cercle. */
    private static boolean deep(Archipelago world, double x, double z) {
        for (int quarter = 0; quarter < 8; quarter++) {
            double way = quarter * Math.PI / 4;
            if (world.sounding(Mth.floor(x + 30 * Math.sin(way)), Mth.floor(z - 30 * Math.cos(way))) < DEPTH) {
                return false;
            }
        }
        return world.sounding(Mth.floor(x), Mth.floor(z)) >= Pilot.DRAUGHT;
    }

    /** Le renvoie au fond, sur ordre. */
    static void calm() {
        List.copyOf(FIGHTS).forEach(one -> one.retreat("Le kraken redescend."));
    }

    static List<String> describe(ServerPlayer player) {
        return FIGHTS.stream().filter(one -> one.act != Act.END && one.head.distanceTo(player) < Voyages.SIGHT)
            .map(one -> "Le kraken : " + Math.round(100 * one.head.getHealth() / one.head.getMaxHealth())
                + " % de sa vie, " + one.arms.stream().filter(KrakenArm::isAlive).count() + " tentacules dehors.")
            .toList();
    }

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

    // ------------------------------------------------------------------ mener le combat

    /** Rend vrai quand il n'en reste rien. */
    private boolean tick() {
        long now = level.getGameTime();
        long spent = now - since;
        LoadedServerShip hull = Voyages.loaded(level, ship).orElse(null);
        arms.removeIf(KrakenArm::isRemoved);
        if (act == Act.END) {
            if (spent > 100) {
                arms.forEach(KrakenArm::discard);
                if (head.isAlive()) {
                    head.discard();
                }
                bar.removeAllPlayers();
            }
            return spent > 100;
        }
        if (hull == null || head.isRemoved()) {
            retreat(null);
            return false;
        }
        if (now % 20 == 0 && !worthwhile(hull, now)) {
            return false;
        }
        bar.setProgress(Mth.clamp(head.getHealth() / head.getMaxHealth(), 0, 1));
        for (KrakenArm arm : arms) {
            follow(hull, arm);
        }
        switch (act) {
            case OMEN -> {
                omen(hull, spent);
                if (spent > OMEN) {
                    assault(hull);
                }
            }
            case ASSAULT -> {
                fight(hull, now);
                if (spent > BREATH && arms.stream().noneMatch(KrakenArm::isAlive) || spent > ASSAULT) {
                    arms.forEach(arm -> arm.take(Posture.SUNK));
                    surface(hull);
                }
            }
            case HEAD -> {
                fight(hull, now);
                glare(hull, spent);
                if (spent > SeaSettings.KRAKEN_SURFACED.get() * 20L) {
                    head.surface(false);
                    if (spent > SeaSettings.KRAKEN_SURFACED.get() * 20L + BREATH) {
                        assault(hull);
                    }
                }
            }
            case END -> { }
        }
        strain(hull);
        return false;
    }

    /** Une fois par seconde : y a-t-il encore quelqu'un à noyer ? */
    private boolean worthwhile(LoadedServerShip hull, long now) {
        crew = aboard();
        for (ServerPlayer player : level.players()) {
            if (player.distanceTo(head) < 120) {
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
            retreat("Le kraken a eu son navire. Il redescend avec.");
        } else if (now - lastSeen > LONELY) {
            retreat(null);
        } else if (!Voyages.awayFromPorts(level, at.x(), at.z()) || HavenGuard.docked(level, hull)) {
            retreat("Le kraken n'aime pas les ports. Il lâche prise.");
        } else if (world.sounding(Mth.floor(at.x()), Mth.floor(at.z())) < Pilot.DRAUGHT) {
            retreat("Trop peu d'eau pour le kraken : il renonce.");
        } else if (now - born > SeaSettings.KRAKEN_MINUTES.get() * 1200L) {
            retreat("Le kraken se lasse, et disparaît.");
        }
        return act != Act.END;
    }

    private Set<ServerPlayer> aboard() {
        return level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()
            && Voyages.under(player).filter(deck -> deck.getId() == ship).isPresent()).collect(Collectors.toSet());
    }

    private Monster measure() {
        return Monster.facing(crew.size(), SeaSettings.KRAKEN_LIFE.get(), SeaSettings.KRAKEN_LIFE_PER_HAND.get(),
            SeaSettings.KRAKEN_ARMS.get(), SeaSettings.KRAKEN_ARMS_MOST.get());
    }

    private void begin(Act next) {
        act = next;
        since = level.getGameTime();
        Waterline.LOGGER.info("mer : kraken du navire {}, {} : {} de vie, {} tentacules", ship, next,
            (int) head.getHealth(), arms.size());
    }

    // ------------------------------------------------------------------ les remous

    private void omen(LoadedServerShip hull, long spent) {
        Vector3dc at = hull.getTransform().getPositionInWorld();
        double way = spent * 0.06;
        double far = 16 - 6.0 * spent / OMEN;
        for (int i = 0; i < 3; i++) {
            double x = at.x() + far * Math.sin(way + i * 0.12);
            double z = at.z() - far * Math.cos(way + i * 0.12);
            puff(ParticleTypes.BUBBLE_COLUMN_UP, x, level.getSeaLevel() - 0.6, z, 4, 1, 0.2);
            puff(ParticleTypes.SPLASH, x, level.getSeaLevel() + 0.1, z, 6, 1.2, 0);
            puff(ParticleTypes.SQUID_INK, x, level.getSeaLevel() - 0.8, z, 1, 1.2, 0);
        }
        if (spent == OMEN - 60) {
            sound(SoundEvents.WARDEN_NEARBY_CLOSEST, 5, 0.5f);
        }
    }

    // ------------------------------------------------------------------ l'assaut

    private void assault(LoadedServerShip hull) {
        crew = aboard();
        might = measure(); // du renfort est monté à bord, ou des hommes manquent
        raise(hull, might.arms());
        begin(Act.ASSAULT);
        sound(SoundEvents.RAVAGER_ROAR, 5, 0.45f);
        Vector3dc at = hull.getTransform().getPositionInWorld();
        Voyages.hail(level, at.x(), at.z(), arms.size() + " tentacules sortent de l'eau ! Tranchez-les, et écartez-vous "
            + "de l'ombre quand ils se dressent.", ChatFormatting.RED);
    }

    private void raise(LoadedServerShip hull, int wanted) {
        int turn = dice.nextInt(2);
        for (int i = 0; i < wanted; i++) {
            int side = (i + turn) % 2 == 0 ? 1 : -1;
            int rank = i / 2;
            int row = (wanted + 1) / 2;
            Berth berth = null;
            for (int tries = 0; tries < 6 && berth == null; tries++) {
                double along = 0.18 + 0.64 * (rank + 0.2 + 0.6 * dice.nextDouble()) / row;
                berth = berth(hull, side, along, Integer.MAX_VALUE).orElse(null);
            }
            KrakenArm arm = berth == null ? null : SeaRegistry.KRAKEN_ARM.get().create(level);
            if (arm == null) {
                continue;
            }
            arm.kraken = this;
            arm.berth = berth;
            arm.target = berth.rail();
            arm.vigour(SeaSettings.KRAKEN_ARM_LIFE.get());
            follow(hull, arm);
            arm.take(Posture.SWAY);
            arm.until = level.getGameTime() + 60 + dice.nextInt(60);
            level.addFreshEntity(arm);
            arms.add(arm);
            splash(arm.position(), 1.5);
        }
    }

    /**
     * Le flanc du navire à cet endroit : la première planche à la flottaison en venant du large, et la lisse au-dessus.
     *
     * @param along 0 à la poupe, 1 à l'étrave, ou l'inverse
     * @param limit jusqu'où chercher vers l'intérieur, en blocs
     */
    private Optional<Berth> berth(LoadedServerShip hull, int side, double along, int limit) {
        AABBic box = hull.getShipAABB();
        if (box == null) {
            return Optional.empty();
        }
        Bow bow = hull.getOrPutAttachment(RigAttachment.class, RigAttachment::new).rig().bow();
        boolean alongX = bow.x() != 0;
        Vector3dc middle = hull.getTransform().getPositionInWorld();
        double sea = hull.getTransform().getWorldToShip()
            .transformPosition(new Vector3d(middle.x(), level.getSeaLevel(), middle.z())).y;
        int water = Mth.floor(sea) - 1;
        int station = alongX ? Mth.floor(Mth.lerp(along, box.minX(), box.maxX()))
            : Mth.floor(Mth.lerp(along, box.minZ(), box.maxZ()));
        int low = alongX ? box.minZ() : box.minX();
        int high = alongX ? box.maxZ() : box.maxX();
        int reach = Math.min(limit, high - low);
        for (int in = 0; in <= reach; in++) {
            int across = side > 0 ? high - in : low + in;
            for (int y = water; y <= water + 2; y++) {
                BlockPos plank = alongX ? new BlockPos(station, y, across) : new BlockPos(across, y, station);
                if (!solid(plank)) {
                    continue;
                }
                int top = y;
                for (int up = y + 1; up < y + 10; up++) {
                    BlockPos above = plank.atY(up);
                    BlockPos out = alongX ? above.offset(0, 0, side) : above.offset(side, 0, 0);
                    top = solid(above) || solid(out) ? up : top;
                }
                double root = across + 0.5 + side * CLEAR;
                double inner = across + 0.5 - 1.5 * side;
                return Optional.of(alongX
                    ? new Berth(new Vector3d(station + 0.5, sea, root), plank, new Vector3d(station + 0.5, top + 1, inner), side)
                    : new Berth(new Vector3d(root, sea, station + 0.5), plank, new Vector3d(inner, top + 1, station + 0.5), side));
            }
        }
        return Optional.empty();
    }

    private boolean solid(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !(state.getBlock() instanceof SailBlock) && !state.getCollisionShape(level, pos).isEmpty();
    }

    /** Sa racine suit la coque, son but aussi : le navire peut virer, il ne lui échappe pas. */
    private void follow(LoadedServerShip hull, KrakenArm arm) {
        var toWorld = hull.getTransform().getShipToWorld();
        Vector3d root = toWorld.transformPosition(new Vector3d(arm.berth.root()));
        arm.setPos(root.x, level.getSeaLevel(), root.z);
        arm.aim(toWorld.transformPosition(new Vector3d(arm.target)));
        if (arm.exposed() && arm.tickCount % 6 == 0) {
            puff(ParticleTypes.SPLASH, root.x, level.getSeaLevel() + 0.1, root.z, 8, 1.4, 0);
        }
    }

    private void fight(LoadedServerShip hull, long now) {
        for (KrakenArm arm : arms) {
            if (!arm.isAlive()) {
                continue;
            }
            switch (arm.posture()) {
                case SWAY -> {
                    if (now >= arm.until) {
                        choose(hull, arm, now);
                    }
                }
                case REARED -> {
                    if (now % 3 == 0) {
                        warn(arm);
                    }
                    if (now >= arm.until) {
                        arm.take(Posture.STRIKE);
                        arm.until = now + IMPACT + STUCK;
                        arm.playSound(SoundEvents.TRIDENT_RIPTIDE_3, 2, 0.6f);
                    }
                }
                case STRIKE -> {
                    if (now == arm.until - STUCK) {
                        smash(arm);
                    }
                    if (now >= arm.until) {
                        rest(arm, now);
                    }
                }
                case GRIP -> squeeze(hull, arm, now);
                case SUNK -> { }
            }
        }
    }

    private void rest(KrakenArm arm, long now) {
        arm.take(Posture.SWAY);
        arm.target = arm.berth.rail();
        arm.until = now + 50 + dice.nextInt(70);
    }

    /** Frapper quelqu'un s'il y a quelqu'un, serrer la coque sinon. */
    private void choose(LoadedServerShip hull, KrakenArm arm, long now) {
        long gripping = arms.stream().filter(one -> one.isAlive() && one.posture() == Posture.GRIP).count();
        List<ServerPlayer> within = crew.stream().filter(player -> player.isAlive()
            && arm.distanceTo(player) < 20).toList();
        if (gripping < (crew.size() > 1 ? 2 : 1) && (within.isEmpty() || dice.nextInt(3) == 0)) {
            arm.target = arm.berth.rail();
            arm.gripped = arm.getHealth();
            arm.take(Posture.GRIP);
            arm.until = now + SeaSettings.KRAKEN_SQUEEZE.get() * 20L;
            arm.playSound(SoundEvents.WARDEN_TENDRIL_CLICKS, 3, 0.5f);
            tell("Un tentacule serre la coque. Tranchez-le avant qu'elle ne cède.");
            return;
        }
        if (within.isEmpty()) {
            rest(arm, now);
            return;
        }
        ServerPlayer prey = within.get(dice.nextInt(within.size()));
        // Il vise l'endroit, pas l'homme : qui bouge s'en tire.
        arm.target = hull.getTransform().getWorldToShip()
            .transformPosition(new Vector3d(prey.getX(), prey.getY(), prey.getZ()));
        arm.take(Posture.REARED);
        arm.until = now + REARING;
        arm.playSound(SoundEvents.RAVAGER_ATTACK, 2, 0.5f);
    }

    private void warn(KrakenArm arm) {
        Vector3f aim = arm.aim();
        for (int i = 0; i < 18; i++) {
            double way = i * Math.PI / 9;
            puff(SHADOW, arm.getX() + aim.x + BLAST * Math.sin(way), arm.getY() + aim.y + 0.25,
                arm.getZ() + aim.z + BLAST * Math.cos(way), 1, 0, 0);
        }
    }

    private void smash(KrakenArm arm) {
        Vector3f aim = arm.aim();
        Vec3 at = arm.position().add(aim.x, aim.y, aim.z);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 2, 0.6f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 2, 0.6f);
        puff(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 24, 1.4, 0.08);
        puff(ParticleTypes.SPLASH, at.x, at.y + 0.5, at.z, 60, 2, 0.2);
        for (ServerPlayer player : level.players()) {
            Vec3 gap = player.position().subtract(at);
            if (gap.horizontalDistance() < BLAST && Math.abs(gap.y) < 3
                    && player.hurt(arm.damageSources().mobAttack(arm), SeaSettings.KRAKEN_BLOW.get())) {
                // Le long du pont, vers l'intérieur : passer par-dessus bord à chaque coup lasserait vite.
                player.knockback(0.7, -aim.x, -aim.z);
            }
        }
    }

    private void squeeze(LoadedServerShip hull, KrakenArm arm, long now) {
        if (arm.getHealth() < arm.gripped - SeaSettings.KRAKEN_ARM_LIFE.get() * 0.4) {
            tell("Il lâche la coque !");
            rest(arm, now);
            return;
        }
        if (now % 25 == 0) {
            arm.playSound(SoundEvents.CHEST_OPEN, 2, 0.4f); // le bois qui travaille
        }
        if (now < arm.until) {
            return;
        }
        int torn = 0;
        AABBic box = hull.getShipAABB();
        Bow bow = hull.getOrPutAttachment(RigAttachment.class, RigAttachment::new).rig().bow();
        for (int i = 0; box != null && i < 12 && torn < SeaSettings.KRAKEN_BREACH.get(); i++) {
            int low = bow.x() != 0 ? box.minX() : box.minZ();
            int size = Math.max(1, bow.x() != 0 ? box.maxX() - box.minX() : box.maxZ() - box.minZ());
            int here = (bow.x() != 0 ? arm.berth.plank().getX() : arm.berth.plank().getZ()) - low;
            double along = (here + 0.5 + dice.nextInt(5) - 2) / size;
            BlockPos plank = berth(hull, arm.berth.side(), Mth.clamp(along, 0, 1), Integer.MAX_VALUE)
                .map(Berth::plank).orElse(null);
            // Jamais un coffre ni une pièce : on ne perd que du bois.
            if (plank != null && level.getBlockEntity(plank) == null && plank.distManhattan(arm.berth.plank()) < 7
                    && level.getBlockState(plank).getDestroySpeed(level, plank) >= 0) {
                Scars.note(level, plank); // le charpentier du bord saura le reboucher
                if (level.destroyBlock(plank, true, arm)) {
                    torn++;
                }
            }
        }
        if (torn > 0) {
            level.playSound(null, arm.blockPosition(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 3, 0.5f);
            Vector3dc at = hull.getTransform().getPositionInWorld();
            Voyages.hail(level, at.x(), at.z(), "La coque a cédé : voie d'eau ! Bouchez le trou, puis pompez.",
                ChatFormatting.RED);
            Waterline.LOGGER.info("mer : le kraken ouvre la coque du navire {}", ship);
        }
        rest(arm, now);
    }

    /** Ce que les tentacules qui serrent font au navire : ils le freinent et le couchent de leur côté. */
    private void strain(LoadedServerShip hull) {
        Vector3dc at = hull.getTransform().getPositionInWorld();
        double east = 0;
        double south = 0;
        boolean held = false;
        for (KrakenArm arm : arms) {
            if (arm.isAlive() && arm.posture() == Posture.GRIP) {
                Vector3d side = hull.getTransform().getShipToWorld().transformDirection(
                    hull.getOrPutAttachment(RigAttachment.class, RigAttachment::new).rig().bow().x() != 0
                        ? new Vector3d(0, 0, arm.berth.side()) : new Vector3d(arm.berth.side(), 0, 0));
                east += PULL * side.x;
                south += PULL * side.z;
                held = true;
            }
        }
        RigAttachment rigging = hull.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
        rigging.drag(east, south);
        rigging.limitSpeed(held ? GRIPPED_SPEED : Double.POSITIVE_INFINITY);
    }

    // ------------------------------------------------------------------ la tête

    private void surface(LoadedServerShip hull) {
        beam = dice.nextBoolean() ? 1 : -1;
        spat = false;
        begin(Act.HEAD);
        place(hull, 1);
        head.surface(true);
        raise(hull, might.guards());
        splash(head.position(), 5);
        sound(SoundEvents.ENDER_DRAGON_GROWL, 6, 0.4f);
        Vector3dc at = hull.getTransform().getPositionInWorld();
        Voyages.hail(level, at.x(), at.z(), "La tête du kraken sort "
            + Voyages.where(head.getX() - at.x(), head.getZ() - at.z())
            + " ! Canons, arcs, tout ce que vous avez !", ChatFormatting.GOLD);
    }

    /** Par le travers du navire, face à lui : là où portent les canons. */
    private void place(LoadedServerShip hull, double haste) {
        Vector3dc at = hull.getTransform().getPositionInWorld();
        double abeam = Voyages.heading(hull) + beam * Math.PI / 2;
        double far = ABEAM + halfBeam(hull);
        double x = at.x() + far * Math.sin(abeam);
        double z = at.z() - far * Math.cos(abeam);
        head.setPos(Mth.lerp(haste, head.getX(), x), level.getSeaLevel(), Mth.lerp(haste, head.getZ(), z));
        head.setYRot((float) Math.toDegrees(Math.atan2(-(at.x() - head.getX()), at.z() - head.getZ())));
    }

    private static double halfBeam(LoadedServerShip hull) {
        AABBic box = hull.getShipAABB();
        return box == null ? 4 : Math.min(box.maxX() - box.minX(), box.maxZ() - box.minZ()) / 2.0;
    }

    private void glare(LoadedServerShip hull, long spent) {
        place(hull, 0.08);
        if (spent % 5 == 0) {
            puff(ParticleTypes.SPLASH, head.getX(), head.getY() + 0.2, head.getZ(), 40, 5, 0.1);
        }
        if (spent >= 120 && spent < 150) { // elle se gonfle avant de cracher
            Vec3 way = new Vec3(-Math.sin(Math.toRadians(head.getYRot())), 0, Math.cos(Math.toRadians(head.getYRot())));
            for (int i = 0; i < 6; i++) {
                Vec3 at = head.position().add(way.scale(4 + (spent - 120) * 0.6 + i * 0.4));
                puff(ParticleTypes.SQUID_INK, at.x, at.y + 3 + 0.1 * (spent - 120), at.z, 3, 0.7, 0.02);
            }
        }
        if (spent == 120) {
            sound(SoundEvents.SQUID_SQUIRT, 5, 0.4f);
        }
        if (spent >= 150 && !spat) {
            spat = true;
            for (ServerPlayer player : aboard()) {
                if (level.canSeeSky(BlockPos.containing(player.getEyePosition()))) { // sous le pont, on y échappe
                    player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 70, 0, false, false));
                    puff(ParticleTypes.SQUID_INK, player.getX(), player.getEyeY(), player.getZ(), 20, 0.6, 0.05);
                }
            }
        }
    }

    // ------------------------------------------------------------------ finir

    /** Un joueur a touché. Le corps souffre aussi d'un tentacule tranché. */
    void wounded(Beast beast, Player player, float amount) {
        if (act == Act.END) {
            return;
        }
        hunters.merge(player.getUUID(), amount, Float::sum);
        if (beast == head) {
            if (!head.isAlive()) {
                slain(player);
            }
            return;
        }
        if (!beast.isAlive()) {
            splash(beast.position(), 2);
            head.setHealth((float) Math.max(0, head.getHealth() - might.toll()));
            if (head.getHealth() <= 0) {
                slain(player);
            } else {
                tell("Tentacule tranché ! Le kraken saigne.");
            }
        }
    }

    private void slain(Player last) {
        free();
        begin(Act.END);
        arms.forEach(arm -> arm.take(Posture.SUNK));
        head.setHealth(0); // elle coule d'elle-même, dehors ou dessous
        bar.setProgress(0);
        sound(SoundEvents.RAVAGER_DEATH, 6, 0.4f);
        List<ServerPlayer> winners = hunters.keySet().stream()
            .map(id -> level.getServer().getPlayerList().getPlayer(id)).filter(one -> one != null).toList();
        int bounty = SeaSettings.KRAKEN_BOUNTY.get();
        Set<UUID> served = new HashSet<>();
        for (ServerPlayer player : winners) {
            if (served.add(player.getUUID())) {
                Seasons.award(player, Deed.MONSTRE, Deed.MONSTRE.worth());
                if (bounty > 0) {
                    Goods.pay(player, bounty);
                    player.sendSystemMessage(Component.literal("Votre part de la prime : " + bounty + " doublons.")
                        .withStyle(ChatFormatting.GOLD));
                }
            }
        }
        Voyages.loaded(level, ship).ifPresent(this::spoils);
        String names = winners.stream().map(one -> one.getGameProfile().getName()).collect(Collectors.joining(", "));
        String news = names + (winners.size() > 1 ? " ont vaincu le kraken." : " a vaincu le kraken.");
        level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(news), false);
        HarbourLink.tell("prise", news, last.getUUID(), CrewReport.of(level.getServer(), last.getUUID()));
        Waterline.LOGGER.info("mer : {} ({} secondes)", news, (level.getGameTime() - born) / 20);
    }

    /** Ce qu'il avait avalé remonte autour du navire. */
    private void spoils(LoadedServerShip hull) {
        Vector3dc at = hull.getTransform().getPositionInWorld();
        Commodity[] all = Commodity.values();
        for (int i = 0; i < SeaSettings.KRAKEN_CRATES.get(); i++) {
            Voyages.adrift(level, at.x(), at.z(), 10, Goods.cargo(all[dice.nextInt(all.length)], 1));
        }
        Treasure.map(level, at.x(), at.z()).ifPresent(map -> Voyages.adrift(level, at.x(), at.z(), 10, map));
    }

    /** @param news ce qu'on en dit alentour, ou rien */
    private void retreat(String news) {
        if (act == Act.END) {
            return;
        }
        free();
        begin(Act.END);
        arms.forEach(arm -> arm.take(Posture.SUNK));
        head.surface(false);
        if (news != null) {
            Voyages.hail(level, head.getX(), head.getZ(), news, ChatFormatting.GRAY);
        }
    }

    private void free() {
        Voyages.loaded(level, ship).ifPresent(hull -> {
            RigAttachment rigging = hull.getOrPutAttachment(RigAttachment.class, RigAttachment::new);
            rigging.drag(0, 0);
            rigging.limitSpeed(Double.POSITIVE_INFINITY);
        });
    }

    // ------------------------------------------------------------------ se faire voir et entendre

    private void tell(String news) {
        crew.forEach(player -> player.displayClientMessage(Component.literal(news), true));
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        level.playSound(null, head.getX(), head.getY(), head.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private void splash(Vec3 at, double wide) {
        puff(ParticleTypes.SPLASH, at.x, level.getSeaLevel() + 0.3, at.z, (int) (60 * wide), wide, 0.3);
        puff(ParticleTypes.CLOUD, at.x, level.getSeaLevel() + 0.5, at.z, (int) (10 * wide), wide, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 3, 0.5f);
    }

    private void puff(ParticleOptions what, double x, double y, double z, int count, double wide, double speed) {
        for (ServerPlayer player : level.players()) { // de loin aussi : le jeu s'arrête sinon à trente-deux blocs
            level.sendParticles(player, what, true, x, y, z, count, wide, 0.1 * wide, wide, speed);
        }
    }
}

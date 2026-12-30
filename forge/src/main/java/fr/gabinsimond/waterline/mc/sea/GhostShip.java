package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Rendezvous;
import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.sea.Shoal;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.Goods;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Le vaisseau fantôme : il sort de la brume au crépuscule, son équipage noyé se lève quand on l'approche, puis son
 * capitaine. Au jour, il n'est plus là. Vaincu, son capitaine paie chacun de ceux qui l'ont blessé, et le navire est à
 * prendre.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class GhostShip implements Affair {

    static final GhostShip CALL = new GhostShip();

    private static final String TAG = "waterline_fantome";
    /** L'équipage se lève quand un vivant est à cette distance. */
    private static final double WAKE = 34;
    /** Et l'on se bat dans ce rayon. */
    private static final double FIGHT = 60;
    private static final int MOST = 8;
    /** Heures du monde : du crépuscule à l'aube. Assez tôt dans la nuit pour qu'on ait le temps d'y aller. */
    private static final int DUSK = 12_200;
    private static final int LATE = 15_500;
    private static final int DAWN = 23_200;
    private static final List<String> NAMES = List.of("La Dame Grise", "Le Vaisseau sans Port", "La Toussaint",
        "Le Dernier Quart", "L'Oubliée");

    private GhostShip() {}

    @Override
    public String title() {
        return "Vaisseau fantôme";
    }

    @Override
    public String told(Call call) {
        return "« " + call.name + " » est sorti de la brume. Il sera reparti au jour.";
    }

    @Override
    public String clue(Call call) {
        return call.found ? "Son équipage s'est levé" : "Cherchez la brume et les feux bleus";
    }

    @Override
    public String settle(ServerLevel level, SeaLedger ledger, Call call) {
        return "Le jour se lève. « " + call.name + " » est retourné à la brume.";
    }

    private static int hour(ServerLevel level) {
        return (int) (level.getDayTime() % 24_000);
    }

    @Override
    public boolean ready(ServerLevel level) {
        return hour(level) >= DUSK && hour(level) <= LATE;
    }

    /** Jusqu'à l'aube, et pas une minute de plus. */
    @Override
    public long left(ServerLevel level, Call call) {
        int hour = hour(level);
        return hour < DUSK - 200 || hour >= DAWN ? 0 : DAWN - hour;
    }

    @Override
    public boolean busy(ServerLevel level, Call call) {
        return false;
    }

    @Override
    public Optional<Call> plan(ServerLevel level, Archipelago world, Random dice) {
        // La nuit est courte : un cercle plus petit, pour qu'on le trouve avant l'aube.
        return Calls.seek(level, world, (x, z) -> Shoal.drifts(world::sounding, x, z), dice)
            .map(spot -> new Call(SeaEvent.FANTOME, NAMES.get(dice.nextInt(NAMES.size())), level.getGameTime(), spot,
                Rendezvous.around(spot, Math.max(40, SeaSettings.CALL_RADIUS.get() * 6 / 10), dice)));
    }

    // ------------------------------------------------------------------ le navire

    @Override
    public boolean build(ServerLevel level, SeaLedger ledger, Call call) {
        double heading = level.getRandom().nextInt(4) * Math.PI / 2;
        Spot spot = call.spot;
        Shipwright.Launched launched = Shipwright.launch(level, "mer/" + Voyager.Kind.PIRATE.file,
            Voyager.Kind.PIRATE.waterline, spot.x(), spot.z(), Shipwright.toward(heading), (places, dice) -> {
                repaint(level, spot, GhostShip::pale);
                places.forEach(place -> level.setBlock(place, Blocks.SOUL_LANTERN.defaultBlockState(), Ruin.QUIET));
            }).orElse(null);
        if (launched == null) {
            return false;
        }
        Voyager one = new Voyager(launched.ship().getId(), Voyager.Kind.PIRATE, call.name, level.getGameTime(),
            spot.x(), spot.z());
        one.ended = level.getGameTime(); // aucun marin de chair à bord
        ledger.launch(one);
        call.ship = one.ship;
        Waterline.LOGGER.info("appel : vaisseau fantôme (navire {}) en {}, {}", one.ship, spot.x(), spot.z());
        return true;
    }

    /** Change son bois avant l'assemblage : il n'y a alors que lui sur cette mer. */
    static void repaint(ServerLevel level, Spot spot, UnaryOperator<BlockState> brush) {
        for (BlockPos pos : BlockPos.betweenClosed(spot.x() - 26, Archipelago.SEA_LEVEL - 10, spot.z() - 26,
                spot.x() + 26, Archipelago.SEA_LEVEL + 40, spot.z() + 26)) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && state.getFluidState().isEmpty()) {
                BlockState pale = brush.apply(state);
                if (pale != state) {
                    level.setBlock(pos, pale, Ruin.QUIET);
                }
            }
        }
    }

    /** Son bois a pris la couleur du fond. */
    private static BlockState pale(BlockState state) {
        if (state.is(Blocks.LANTERN)) {
            return same(state, Blocks.SOUL_LANTERN);
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String name = id.getPath();
        for (String wood : List.of("dark_oak_", "spruce_", "oak_", "birch_", "jungle_", "acacia_", "mangrove_")) {
            if (id.getNamespace().equals("minecraft") && name.replace("stripped_", "").startsWith(wood)) {
                String warped = name.replace(wood, "warped_").replaceAll("_log$", "_stem").replaceAll("_wood$", "_hyphae");
                return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(warped))
                    .map(block -> same(state, block)).orElse(state);
            }
        }
        return state;
    }

    /** Un autre bloc, tourné comme celui-ci. */
    static BlockState same(BlockState from, Block block) {
        BlockState to = block.defaultBlockState();
        for (Property<?> property : from.getProperties()) {
            to = copy(from, to, property);
        }
        return to;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.hasProperty(property) ? to.setValue(property, from.getValue(property)) : to;
    }

    /** Vrai tant que les morts le tiennent : personne ne prend sa barre. */
    static boolean holds(ServerLevel level, long ship) {
        Call call = call(level);
        return call != null && call.ship == ship;
    }

    // ------------------------------------------------------------------ le combat

    @Override
    public boolean over(ServerLevel level, SeaLedger ledger, Call call) {
        Voyager one = ledger.voyager(call.ship).orElse(null);
        if (one == null || one.sunk) {
            Calls.tell(level, "« " + call.name + " » a sombré une seconde fois.", ChatFormatting.GRAY);
            return true;
        }
        LoadedServerShip hull = Voyages.loaded(level, call.ship).orElse(null);
        if (hull == null) {
            return false;
        }
        Vector3dc at = hull.getTransform().getPositionInWorld();
        mist(level, at);
        List<ServerPlayer> near = level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()
            && Math.hypot(Calls.at(player).x - at.x(), Calls.at(player).z - at.z()) < FIGHT).toList();
        if (near.isEmpty()) {
            return false;
        }
        List<Revenant> men = men(level, at);
        men.stream().filter(man -> man.isInWater() && level.getGameTime() % 60 == 0).forEach(man -> aboard(level, hull, man));
        if (call.wave == 0 && near.stream().anyMatch(player ->
                Math.hypot(Calls.at(player).x - at.x(), Calls.at(player).z - at.z()) < WAKE)) {
            int crew = Math.min(MOST, SeaSettings.GHOST_CREW.get() + near.size());
            for (int i = 0; i < crew; i++) {
                rise(level, hull, SeaRegistry.DROWNED_SAILOR.get());
            }
            call.wave = 1;
            call.spot = new Spot((int) at.x(), (int) at.z());
            sound(level, at, SoundEvents.BELL_RESONATE, 0.5f);
            Calls.found(near.get(0), call, near.get(0).getGameProfile().getName() + " a réveillé l'équipage de « "
                + call.name + " ».");
        } else if (call.wave == 1 && men.isEmpty() || call.wave == 2 && men.stream().noneMatch(Revenant::isCaptain)) {
            Revenant captain = rise(level, hull, SeaRegistry.DROWNED_CAPTAIN.get());
            if (captain != null) {
                captain.vigour(SeaSettings.CAPTAIN_LIFE.get()
                    + (double) SeaSettings.CAPTAIN_LIFE_PER_HAND.get() * near.size());
                call.wave = 2;
                ledger.setDirty();
                sound(level, at, SoundEvents.WITHER_SPAWN, 0.6f);
                Voyages.hail(level, at.x(), at.z(), "Le capitaine mort monte sur le pont. Quand il lève son ancre, reculez.",
                    ChatFormatting.GOLD);
            }
        }
        return false;
    }

    private static void sound(ServerLevel level, Vector3dc at, net.minecraft.sounds.SoundEvent sound, float pitch) {
        level.playSound(null, at.x(), at.y(), at.z(), sound, SoundSource.HOSTILE, 4, pitch);
    }

    private static List<Revenant> men(ServerLevel level, Vector3dc at) {
        return level.getEntitiesOfClass(Revenant.class, new AABB(at.x() - 1, at.y() - 1, at.z() - 1, at.x() + 1,
            at.y() + 1, at.z() + 1).inflate(FIGHT + 20), man -> man.isAlive() && ours(man));
    }

    private static Revenant rise(ServerLevel level, LoadedServerShip hull, EntityType<Revenant> kind) {
        Revenant man = kind.create(level);
        if (man == null || !aboard(level, hull, man)) {
            return null;
        }
        man.arm();
        man.addTag(TAG);
        level.addFreshEntity(man);
        return man;
    }

    private static boolean aboard(ServerLevel level, LoadedServerShip hull, Revenant man) {
        Vec3 rail = Haunting.rail(level, hull, level.getRandom().nextBoolean() ? 1 : -1);
        if (rail == null) {
            return false;
        }
        man.moveTo(rail.x, rail.y, rail.z, man.getYRot(), 0);
        SeaFight.puff(level, ParticleTypes.SOUL, rail.x, rail.y + 1, rail.z, 8, 0.5, 0.03);
        return true;
    }

    /** La brume et les feux bleus : c'est à cela qu'on le reconnaît de loin. */
    private static void mist(ServerLevel level, Vector3dc at) {
        double sea = level.getSeaLevel();
        for (int i = 0; i < 14; i++) {
            double way = level.getRandom().nextDouble() * 2 * Math.PI;
            double far = 10 + 16 * level.getRandom().nextDouble();
            double x = at.x() + far * Math.sin(way);
            double z = at.z() + far * Math.cos(way);
            SeaFight.puff(level, ParticleTypes.CLOUD, x, sea + 1, z, 6, 2.5, 0.01);
            if (i % 2 == 0) {
                SeaFight.puff(level, ParticleTypes.SOUL_FIRE_FLAME, x, sea + 0.6, z, 2, 1, 0.01);
                SeaFight.puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, x, sea + 1, z, 1, 1, 0.01);
            }
        }
        if (level.getGameTime() % 160 == 0) {
            sound(level, at, SoundEvents.BELL_BLOCK, 0.5f);
        }
    }

    @Override
    public void tidy(ServerLevel level, Call call) {
        LoadedServerShip hull = Voyages.loaded(level, call.ship).orElse(null);
        if (hull != null) {
            men(level, hull.getTransform().getPositionInWorld()).forEach(Entity::discard);
        }
        if (!call.beaten) {
            SeaLedger.of(level.getServer()).voyager(call.ship).filter(one -> !one.sunk)
                .ifPresent(one -> Voyages.erase(level, one));
        }
    }

    private static boolean ours(Entity entity) {
        return entity instanceof Revenant && entity.getTags().contains(TAG);
    }

    private static Call call(ServerLevel level) {
        Call call = SeaLedger.of(level.getServer()).call();
        return call != null && call.kind == SeaEvent.FANTOME ? call : null;
    }

    /** Les morts d'une autre nuit ne reviennent pas. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level && ours(event.getEntity())
                && call(level) == null) {
            event.setCanceled(true);
        }
    }

    /** Retient qui s'est battu. */
    @SubscribeEvent
    public static void onHurt(LivingDamageEvent event) {
        if (ours(event.getEntity()) && event.getSource().getEntity() instanceof ServerPlayer player) {
            Call call = call(player.serverLevel());
            if (call != null) {
                call.finishers.add(player.getUUID());
                SeaLedger.of(player.server).setDirty();
            }
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!ours(event.getEntity()) || !((Revenant) event.getEntity()).isCaptain()
                || !(event.getEntity().level() instanceof ServerLevel level) || call(level) == null) {
            return;
        }
        Call call = call(level);
        Entity last = event.getEntity();
        call.beaten = true;
        List<ServerPlayer> winners = SeaFight.reward(level, call.finishers, SeaSettings.GHOST_BOUNTY.get(),
            Deed.MONSTRE.worth());
        Commodity[] all = Commodity.values();
        for (int i = 0; i < SeaSettings.GHOST_CRATES.get(); i++) {
            Voyages.adrift(level, last.getX(), last.getZ(), 12, Goods.cargo(all[level.getRandom().nextInt(all.length)], 1));
        }
        Treasure.map(level, last.getX(), last.getZ()).ifPresent(map ->
            Voyages.adrift(level, last.getX(), last.getZ(), 12, map));
        Calls.close(level, call);
        if (winners.isEmpty()) {
            Calls.tell(level, "Le capitaine de « " + call.name + " » est retombé dans la mer.", ChatFormatting.GOLD);
        } else {
            SeaFight.boast(level, winners, winners.get(0), "le capitaine de « " + call.name + " »");
        }
        Voyages.hail(level, last.getX(), last.getZ(), "Le vaisseau n'appartient plus à personne. Prenez la barre.",
            ChatFormatting.GOLD);
    }
}

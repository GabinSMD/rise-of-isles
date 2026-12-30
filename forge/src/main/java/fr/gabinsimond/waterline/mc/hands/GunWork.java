package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.core.gunnery.LoadingCycle;
import fr.gabinsimond.waterline.core.gunnery.LoadingCycle.Stage;
import fr.gabinsimond.waterline.core.gunnery.Munition;
import fr.gabinsimond.waterline.core.gunnery.Vec3;
import fr.gabinsimond.waterline.core.sea.Gunlayer;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlock;
import fr.gabinsimond.waterline.mc.gunnery.CannonBlockEntity;
import fr.gabinsimond.waterline.mc.gunnery.CannonFiring;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import fr.gabinsimond.waterline.mc.gunnery.Vectors;
import fr.gabinsimond.waterline.mc.mooring.Roads;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.sea.SeaLedger;
import fr.gabinsimond.waterline.mc.sea.Voyager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/** Le travail des canonniers : garder les pièces chargées, et tirer quand l'ennemi passe devant. */
final class GunWork {

    /** Deux gargousses : assez pour trouer une coque à portée, sans vider la soute. */
    private static final int CHARGES = 2;
    /** Celui qui nous a touchés reste un ennemi ce temps-là. */
    private static final int GRUDGE = 60 * 20;

    private final ShipHands crew;
    private LoadedServerShip foe;
    private long looked = -100;

    GunWork(ShipHands crew) {
        this.crew = crew;
    }

    boolean engaged() {
        return foe != null;
    }

    void work(Shipmate one) {
        List<BlockPos> mine = mine(one);
        if (mine.isEmpty()) {
            crew.idle(one, crew.deck.middle(), "n'a pas de pièce à servir");
            return;
        }
        look();
        boolean peace = HavenGuard.docked(crew.level, crew.ship) || Roads.within(crew.level, crew.ship);
        if (foe != null && !peace) {
            for (BlockPos pos : mine) {
                if (bears(pos).isPresent() && gun(pos).cycle().stage() == Stage.LOADED) {
                    if (serve(one, pos)) {
                        one.doing = "fait feu";
                        fire(pos);
                    }
                    return;
                }
            }
            mine.sort(Comparator.comparing(pos -> !facesFoe(pos)));
        }
        for (BlockPos pos : mine) {
            LoadingCycle cycle = gun(pos).cycle();
            if (cycle.stage() != Stage.LOADED && supplied(one, cycle)) {
                one.doing = "charge une pièce";
                if (serve(one, pos) && crew.done(one, pos, HandsSettings.GESTURE.get())) {
                    load(pos);
                }
                return;
            }
        }
        boolean ready = mine.stream().anyMatch(pos -> gun(pos).cycle().stage() == Stage.LOADED);
        crew.idle(one, mine.get(0), !ready ? "n'a plus de munitions" : foe != null && !peace ? "attend l'ennemi dans sa ligne de tir"
            : "pièces chargées");
    }

    /** À chacun ses pièces, prises alternativement : il en a ainsi des deux bords. */
    private List<BlockPos> mine(Shipmate one) {
        List<Shipmate> gunners = crew.bodies.values().stream().filter(any -> any.hand().duty == Duty.CANONNIER).toList();
        List<BlockPos> all = crew.deck.guns.stream()
            .filter(pos -> crew.level.getBlockEntity(pos) instanceof CannonBlockEntity)
            .sorted(Comparator.comparing((BlockPos pos) -> facing(pos)).thenComparing(pos -> pos)).toList();
        List<BlockPos> mine = new ArrayList<>();
        for (int i = Math.max(0, gunners.indexOf(one)); i < all.size(); i += Math.max(1, gunners.size())) {
            mine.add(all.get(i));
        }
        return mine;
    }

    private CannonBlockEntity gun(BlockPos pos) {
        return (CannonBlockEntity) crew.level.getBlockEntity(pos);
    }

    private Direction facing(BlockPos pos) {
        BlockState state = crew.level.getBlockState(pos);
        return state.getBlock() instanceof CannonBlock ? state.getValue(CannonBlock.FACING) : Direction.NORTH;
    }

    /** Vrai une fois à son poste, derrière la pièce. */
    private boolean serve(Shipmate one, BlockPos pos) {
        boolean there = one.near(crew.deck, ShipDeck.cell(pos.relative(facing(pos).getOpposite())), 2);
        if (there) {
            one.face(facing(pos));
        }
        return there;
    }

    // ------------------------------------------------------------------ charger

    private boolean supplied(Shipmate one, LoadingCycle cycle) {
        if (cycle.stage() == Stage.FOUL) {
            return true;
        }
        boolean powder = cycle.charges() < CHARGES;
        boolean held = crew.deck.count(stack -> stack.is(powder ? GunneryRegistry.POWDER.get() : GunneryRegistry.SHOT.get())) > 0;
        if (!held) {
            crew.lack(one, powder ? "Plus une gargousse dans les coffres du bord." : "Plus un boulet dans les coffres du bord.");
        }
        return held;
    }

    private void load(BlockPos pos) {
        CannonBlockEntity gun = gun(pos);
        LoadingCycle cycle = gun.cycle();
        LoadingCycle.Step step;
        SoundEvent sound;
        if (cycle.stage() == Stage.FOUL) {
            step = cycle.swab();
            sound = SoundEvents.WOOL_PLACE;
        } else if (cycle.charges() < CHARGES) {
            step = cycle.addCharge();
            sound = SoundEvents.SAND_PLACE;
            if (step.accepted() && !crew.deck.take(stack -> stack.is(GunneryRegistry.POWDER.get()))) {
                return;
            }
        } else {
            step = cycle.loadShot(Munition.SOLID);
            sound = SoundEvents.ANVIL_STEP;
            if (step.accepted() && !crew.deck.take(stack -> stack.is(GunneryRegistry.SHOT.get()))) {
                return;
            }
        }
        if (step.accepted()) {
            gun.advance(step.next());
            crew.level.playSound(null, pos, sound, SoundSource.BLOCKS, 1, 0.8f);
        }
    }

    // ------------------------------------------------------------------ viser

    /** L'ennemi le plus proche, une fois par seconde. */
    private void look() {
        if (crew.now() - looked < 20) {
            return;
        }
        looked = crew.now();
        LoadedServerShip was = foe;
        foe = null;
        if (crew.fire == ShipHands.Fire.CESSEZ) {
            return;
        }
        Vector3dc at = crew.ship.getTransform().getPositionInWorld();
        double nearest = HandsSettings.RANGE.get();
        String dimension = VSGameUtilsKt.getDimensionId(crew.level);
        for (LoadedServerShip other : VSGameUtilsKt.getShipObjectWorld(crew.level).getLoadedShips()) {
            Vector3dc there = other.getTransform().getPositionInWorld();
            double away = Math.hypot(there.x() - at.x(), there.z() - at.z());
            if (away < nearest && other.getId() != crew.ship.getId() && dimension.equals(other.getChunkClaimDimension())
                    && hostile(other)) {
                nearest = away;
                foe = other;
            }
        }
        if (foe != null && (was == null || was.getId() != foe.getId())) {
            crew.of(Duty.CANONNIER).ifPresent(one -> crew.say(one, "Ennemi à portée. Mettez-le par notre travers !"));
        }
    }

    private boolean hostile(LoadedServerShip other) {
        CrewLedger ledger = CrewLedger.of(crew.level.getServer());
        if (ledger.isWreck(other.getId()) || HavenGuard.docked(crew.level, other) || Roads.within(crew.level, other)) {
            return false;
        }
        boolean any = crew.fire == ShipHands.Fire.VOLONTE;
        Voyager voyager = SeaLedger.of(crew.level.getServer()).voyager(other.getId()).orElse(null);
        if (voyager != null) {
            return voyager.sails() && (any || voyager.pirate() || voyager.fights(crew.ship.getId()));
        }
        UUID owner = ledger.masterOf(other.getId()).orElse(null);
        if (owner == null || owner.equals(crew.captain) || ledger.roster().together(owner, crew.captain)) {
            return false;
        }
        return any || Shipwrecks.assailant(crew.ship.getId(), crew.now(), GRUDGE)
            .filter(gunner -> gunner.equals(owner) || ledger.roster().together(gunner, owner)).isPresent();
    }

    private Vec3 axis(BlockPos pos) {
        Direction facing = facing(pos);
        return Vectors.direction(crew.ship.getTransform().getShipToWorld(), new Vec3(facing.getStepX(), 0, facing.getStepZ()));
    }

    private Vec3 muzzle(BlockPos pos) {
        return Vectors.point(crew.ship.getTransform().getShipToWorld(),
            new Vec3(pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5)).plus(axis(pos).scale(CannonFiring.MUZZLE));
    }

    private boolean facesFoe(BlockPos pos) {
        return axis(pos).dot(Vectors.core(foe.getTransform().getPositionInWorld()).minus(muzzle(pos)).normalized()) > 0.5;
    }

    /** La direction où tirer avec cette pièce, ou vide si elle ne porte pas sur l'ennemi. */
    private Optional<Vec3> bears(BlockPos pos) {
        if (!facesFoe(pos)) {
            return Optional.empty();
        }
        var box = foe.getWorldAABB();
        // À la flottaison, comme un joueur qui veut couler.
        Vec3 target = new Vec3((box.minX() + box.maxX()) / 2, crew.level.getSeaLevel() - 0.3
            + 1.5 * crew.level.getRandom().nextDouble(), (box.minZ() + box.maxZ()) / 2);
        return Gunlayer.lay(muzzle(pos), axis(pos), Vectors.direction(crew.ship.getTransform().getShipToWorld(), Vec3.UP),
            CannonFiring.PIECE.muzzleVelocity(Math.max(1, gun(pos).cycle().charges())), target,
            Vectors.core(foe.getVelocity()).minus(Vectors.core(crew.ship.getVelocity())));
    }

    private void fire(BlockPos pos) {
        Vec3 aim = bears(pos).orElse(null);
        CannonBlockEntity gun = gun(pos);
        LoadingCycle.Step step = gun.cycle().fire(crew.now(), CannonFiring.PIECE);
        if (aim == null || !step.accepted()) {
            return;
        }
        gun.advance(step.next());
        CannonFiring.volley(crew.level, muzzle(pos), aim, step.fired().charges(),
            Math.toRadians(HandsSettings.ERROR.get() / 10.0), Vectors.core(crew.ship.getVelocity()), crew.master);
    }
}

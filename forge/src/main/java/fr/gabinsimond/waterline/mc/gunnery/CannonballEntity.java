package fr.gabinsimond.waterline.mc.gunnery;

import fr.gabinsimond.waterline.core.gunnery.Ballistics;
import fr.gabinsimond.waterline.core.gunnery.Grapeshot;
import fr.gabinsimond.waterline.core.gunnery.Penetration;
import fr.gabinsimond.waterline.core.gunnery.Penetration.Outcome;
import fr.gabinsimond.waterline.core.gunnery.Vec3;
import fr.gabinsimond.waterline.core.gunnery.VoxelTraversal.Voxel;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.hands.Scars;
import fr.gabinsimond.waterline.mc.isle.IsleGuard;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.repute.Reputation;
import fr.gabinsimond.waterline.mc.sea.BeastPart;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Le boulet en vol. Il avance par sous-pas et casse ce que {@link Penetration} lui désigne.
 *
 * <p>La mer protège ce qu'elle couvre : passé la surface, il ne perce plus rien. On coule un navire
 * en le touchant à la flottaison.
 *
 * <p>Il ne connaît ni brèche ni voie d'eau : il ouvre des trous, le reste du mod les voit. Le
 * client ne fait que le dessiner.
 */
public final class CannonballEntity extends Entity implements ItemSupplier {

    private static final int MAX_AGE = 15 * 20;

    private Ballistics.State state;
    private Penetration.Projectile shot;
    private UUID gunner;

    /** Un boulet traverse une personne, il ne la frappe pas à chaque sous-pas. */
    private final Set<Integer> struck = new HashSet<>();

    public CannonballEntity(EntityType<? extends CannonballEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    static void launch(ServerLevel level, Vec3 position, Vec3 velocity,
                       Penetration.Projectile shot, Entity gunner) {
        CannonballEntity ball = new CannonballEntity(GunneryRegistry.CANNONBALL.get(), level);
        ball.state = new Ballistics.State(position, velocity);
        ball.shot = shot;
        if (gunner != null) {
            ball.gunner = gunner.getUUID();
            ball.struck.add(gunner.getId());
        }
        ball.setPos(Vectors.game(position));
        level.addFreshEntity(ball);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (state == null || tickCount > MAX_AGE
                || state.position().y() < level.getMinBuildHeight()) {
            discard();
            return;
        }
        Vec3 before = state.position();
        double dt = Ballistics.TICK_SECONDS / Ballistics.SUBSTEPS_PER_TICK;
        for (int i = 0; i < Ballistics.SUBSTEPS_PER_TICK && !isRemoved(); i++) {
            fly(level, dt);
        }
        trail(level, before, state.position());
        setPos(Vectors.game(state.position()));
    }

    private void fly(ServerLevel level, double dt) {
        Ballistics.State next = Ballistics.step(state, dt, Ballistics.AIR_DRAG);
        Vec3 from = state.position();
        Vec3 to = next.position();
        if (!level.isLoaded(BlockPos.containing(to.x(), to.y(), to.z()))) {
            discard();
            return;
        }
        AABB path = new AABB(Vectors.game(from), Vectors.game(to));
        List<Ship> ships = new ArrayList<>();
        VSGameUtilsKt.getShipsIntersecting(level, path.inflate(0.5)).forEach(ships::add);

        // Le monde et chaque navire voient le même segment. Le premier touché décide.
        Penetration.Result best = Penetration.traverse(from, to, next.velocity(), shot,
            WorldMedium.land(level, pos -> ships.stream().anyMatch(s -> s.getWorldAABB()
                .containsPoint(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)),
                pos -> IsleGuard.mayShell(level, pos, gunner)),
            Penetration.Config.defaults());
        Ship hit = null;
        for (Ship ship : ships) {
            var toShip = ship.getTransform().getWorldToShip();
            Penetration.Result one = Penetration.traverse(Vectors.point(toShip, from),
                Vectors.point(toShip, to), Vectors.direction(toShip, next.velocity()), shot,
                WorldMedium.ship(level), Penetration.Config.defaults());
            if (one.contactDistance() < best.contactDistance()) {
                best = one;
                hit = ship;
            }
        }
        Vec3 position = best.position();
        Vec3 velocity = best.velocity();
        if (hit != null) {
            position = Vectors.point(hit.getTransform().getShipToWorld(), position);
            velocity = Vectors.direction(hit.getTransform().getShipToWorld(), velocity);
            apply(level, best, pos -> true);
            if (gunner != null && !(best.broken().isEmpty() && best.torn().isEmpty())) {
                Shipwrecks.hit(hit.getId(), gunner, level.getGameTime());
                Reputation.fired(level, hit.getId(), gunner);
            }
        } else {
            apply(level, best, pos -> IsleGuard.mayShell(level, pos, gunner));
        }
        // Jusqu'au point d'arrêt seulement : derrière la muraille, on est à l'abri.
        strike(level, from, position);
        state = new Ballistics.State(position, velocity);
        if (best.outcome() == Outcome.STOPPED) {
            land(level, position);
            discard();
        }
    }

    private static void apply(ServerLevel level, Penetration.Result result,
                              Predicate<BlockPos> tearable) {
        for (Voxel voxel : result.broken()) {
            BlockPos pos = new BlockPos(voxel.x(), voxel.y(), voxel.z());
            Scars.note(level, pos);
            // Une caisse éventrée rend son contenu, sinon couler un marchand ruinerait la prise.
            level.destroyBlock(pos, level.getBlockState(pos).is(PortRegistry.CRATE.get()));
        }
        for (Penetration.SailTear tear : result.torn()) {
            BlockPos pos = new BlockPos(tear.voxel().x(), tear.voxel().y(), tear.voxel().z());
            BlockState sail = level.getBlockState(pos);
            if (sail.is(WaterlineBlocks.SAIL.get()) && tearable.test(pos)) {
                level.setBlock(pos, sail.setValue(SailBlock.INTEGRITY,
                    Math.max(0, sail.getValue(SailBlock.INTEGRITY) - tear.notches())),
                    Block.UPDATE_ALL);
            }
        }
    }

    private void strike(ServerLevel level, Vec3 from, Vec3 to) {
        double speed = state.velocity().length();
        float damage = (float) Grapeshot.damage(0.5 * shot.mass() * speed * speed);
        Entity shooter = gunner == null ? null : level.getPlayerByUUID(gunner);
        AABB path = new AABB(Vectors.game(from), Vectors.game(to)).inflate(1.0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, path,
                v -> v.isAlive() && !v.isSpectator() && !struck.contains(v.getId()))) {
            AABB body = victim.getBoundingBox().inflate(0.15);
            if (body.contains(Vectors.game(from))
                    || body.clip(Vectors.game(from), Vectors.game(to)).isPresent()) {
                struck.add(victim.getId());
                victim.hurt(level.damageSources().thrown(this, shooter), damage);
            }
        }
        // Un monstre se touche morceau par morceau, et une seule fois par boulet.
        for (Entity piece : level.getEntities(this, path, one -> one instanceof BeastPart && one.isPickable())) {
            AABB body = piece.getBoundingBox().inflate(0.15);
            if ((body.contains(Vectors.game(from)) || body.clip(Vectors.game(from), Vectors.game(to)).isPresent())
                    && struck.add(((BeastPart) piece).getParent().getId())) {
                piece.hurt(level.damageSources().thrown(this, shooter), damage);
            }
        }
    }

    private void trail(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 step = to.minus(from).scale(0.25);
        for (int i = 1; i <= 4; i++) {
            Vec3 at = from.plus(step.scale(i));
            level.sendParticles(ParticleTypes.SMOKE, at.x(), at.y(), at.z(), 1, 0.02, 0.02, 0.02, 0);
        }
    }

    private void land(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at.x(), at.y(), at.z());
        boolean sea = level.getFluidState(pos).is(FluidTags.WATER);
        level.sendParticles(sea ? ParticleTypes.SPLASH : ParticleTypes.POOF,
            at.x(), at.y() + 0.3, at.z(), sea ? 40 : 12, 0.3, 0.6, 0.3, 0.1);
        level.playSound(null, at.x(), at.y(), at.z(),
            sea ? SoundEvents.GENERIC_SPLASH : SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 2f, 0.7f);
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(GunneryRegistry.SHOT.get());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }

    @Override
    protected void defineSynchedData() {}

    /** Jamais sauvegardé : un boulet ne survit pas à un redémarrage. */
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}

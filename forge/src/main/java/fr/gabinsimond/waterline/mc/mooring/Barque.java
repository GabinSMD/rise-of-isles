package fr.gabinsimond.waterline.mc.mooring;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * La barque d'un navire, ou celle qu'a prêtée le passeur.
 *
 * <p>Elle navigue comme le canot de Minecraft, qui règle déjà les touches, l'eau et le réseau. Ce qui est à nous : cinq
 * places, un second rameur qui la fait aller plus vite, et une barque qui rentre à son bord. La disposition des places
 * s'inspire de la « rowboat » d'Aleki's Nifty Ships (MIT).
 */
public final class Barque extends Boat {

    /** Les bancs : de côté, puis vers l'arrière, en blocs. Le premier arrivé rame, le deuxième aussi. */
    private static final double[][] SEATS = {{0, 0.42}, {0, -0.9}, {-0.33, 1.7}, {0.33, 1.7}, {0, -1.65}};
    private static final double[] HEIGHTS = {0.33, 0.33, 0.45, 0.45, 0.45};

    /** Seul, on va moins vite qu'à deux. */
    private static final double ALONE = 0.95;
    private static final double TOGETHER = 0.98;

    /** Vide à côté de son navire, elle est hissée à bord après ce temps, en ticks. */
    private static final int HOIST = 60;

    private static final String SHIP = "navire";
    private static final String WAITING = "attend";

    /** Le navire dont elle est la barque, ou zéro si on l'a prêtée. */
    private long ship;
    private int idle;

    /** Vrai pour celle qui attend au ponton, à qui la veut : elle ne disparaît pas tant que personne n'y monte. */
    private boolean waiting;

    /** Sans demander à descendre pendant ce temps, on a relâché la touche, en ticks. */
    private static final int RELEASED = 10;

    /** Ceux qui sont montés accroupis, depuis l'ancre, et la dernière fois que la touche a demandé à descendre. */
    private final Map<UUID, Integer> crouched = new HashMap<>();

    public Barque(EntityType<? extends Boat> type, Level level) {
        super(type, level);
    }

    public long ship() {
        return ship;
    }

    boolean waiting() {
        return waiting;
    }

    void await() {
        waiting = true;
        setCustomName(Component.literal("Barque libre"));
        setCustomNameVisible(true);
    }

    void belongTo(long owner) {
        ship = owner;
    }

    // ------------------------------------------------------------------ naviguer

    @Override
    public void tick() {
        super.tick();
        if (isControlledByLocalInstance() && getControllingPassenger() != null) {
            double pull = getPassengers().size() > 1 ? TOGETHER : ALONE;
            setDeltaMovement(getDeltaMovement().multiply(pull, 1, pull));
        }
        if (!level().isClientSide && level() instanceof ServerLevel server) {
            idle = isVehicle() ? 0 : idle + 1;
            if (waiting && isVehicle()) {
                waiting = false;
                setCustomName(null);
                setCustomNameVisible(false);
            }
            if (tickCount % 10 == 0 && Barques.done(server, this, idle)) {
                discard();
            }
        }
    }

    boolean hoistable(int emptyFor) {
        return emptyFor >= HOIST;
    }

    // ------------------------------------------------------------------ s'asseoir

    void seat(ServerPlayer player) {
        if (player.isShiftKeyDown()) {
            crouched.put(player.getUUID(), tickCount);
        }
        if (player.startRiding(this, true)) {
            player.resetFallDistance();
        }
    }

    /**
     * Demandé à chaque descente : vrai tant que la touche qui a mis la barque à l'eau n'a pas été relâchée. Minecraft
     * redemande à chaque tick où elle est enfoncée.
     */
    boolean holds(Entity rower) {
        Integer last = crouched.remove(rower.getUUID());
        if (isRemoved() || last == null || !rower.isShiftKeyDown() || tickCount - last > RELEASED) {
            return false;
        }
        crouched.put(rower.getUUID(), tickCount);
        return true;
    }

    @Override
    protected int getMaxPassengers() {
        return level().isClientSide ? SEATS.length : MooringSettings.SEATS.get();
    }

    /** Ni bête ni habitant : une vache prendrait la place du rameur. */
    @Override
    protected boolean canAddPassenger(Entity one) {
        return one instanceof Player && super.canAddPassenger(one);
    }

    boolean roomy() {
        return getPassengers().size() < getMaxPassengers();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sailor && !Barques.welcome(this, sailor)) {
            sailor.displayClientMessage(Component.literal("Cette barque est celle d'un autre équipage."), true);
            return InteractionResult.CONSUME;
        }
        return super.interact(player, hand);
    }

    /** Le canot de Minecraft fait tourner ses passagers avec lui ; seule la place est à nous. */
    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        int seat = Mth.clamp(getPassengers().indexOf(rider), 0, SEATS.length - 1);
        Vec3 at = new Vec3(SEATS[seat][0], HEIGHTS[seat] + rider.getMyRidingOffset(), -SEATS[seat][1])
            .yRot(-getYRot() * Mth.DEG_TO_RAD).add(position());
        super.positionRider(rider, (who, x, y, z) -> move.accept(who, at.x, at.y, at.z));
    }

    // ------------------------------------------------------------------ durer

    /** Dans une rade, on ne coule pas les barques. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !(level() instanceof ServerLevel server && Roads.neutral(server, getX(), getZ())
            && !source.isCreativePlayer()) && super.hurt(source, amount);
    }

    /** Elle ne tombe pas en planches : son navire en remet une à l'eau. */
    @Override
    public Item getDropItem() {
        return Items.AIR;
    }

    @Override
    public ItemStack getPickResult() {
        return ItemStack.EMPTY;
    }

    /** Du pont à l'eau, il y a de la hauteur : elle n'y éclate pas. */
    @Override
    protected void checkFallDamage(double fallen, boolean landed, BlockState on, BlockPos at) {
        resetFallDistance();
    }

    /** Celle qui attend se prend aussi par la proue ou la poupe : sa boîte, elle, n'a que la place du rameur. */
    @Override
    public float getPickRadius() {
        return hasCustomName() && !isVehicle() ? 0.9f : super.getPickRadius();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(2.2, 1.5, 2.2);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong(SHIP, ship);
        tag.putBoolean(WAITING, waiting);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ship = tag.getLong(SHIP);
        waiting = tag.getBoolean(WAITING);
    }
}

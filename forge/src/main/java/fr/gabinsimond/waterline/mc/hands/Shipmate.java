package fr.gabinsimond.waterline.mc.hands;

import fr.gabinsimond.waterline.core.crew.DeckWalk;
import fr.gabinsimond.waterline.core.crew.DeckWalk.Cell;
import fr.gabinsimond.waterline.core.crew.Duty;
import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.folk.Speaker;
import fr.gabinsimond.waterline.mc.gunnery.CannonballEntity;
import fr.gabinsimond.waterline.mc.gunnery.GunneryRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/**
 * Le corps d'un marin engagé. Il ne pense pas : {@link ShipHands} lui dit où aller et quoi faire. Il ne quitte jamais sa
 * {@link Perch}, qui marche pour lui, et ne tombe donc pas à l'eau.
 */
public final class Shipmate extends PathfinderMob implements Speaker {

    private static final EntityDataAccessor<String> LOOK =
        SynchedEntityData.defineId(Shipmate.class, EntityDataSerializers.STRING);

    /** Blocs par tick : le pas d'un joueur qui ne court pas. */
    private static final double PACE = 0.16;
    /** D'un bout à l'autre du navire, on l'entend quand on l'appelle. */
    private static final double EARSHOT = 64;
    /** Le plus qu'un boulet lui enlève. */
    private static final float BALL = 7;

    /** À qui il obéit. Nul chez le client, et tant qu'il n'est pas à bord. */
    private UUID captain;
    private Hand hand;
    private ShipDeck deck;
    private Cell at;
    private Cell goal;
    private List<Cell> path = List.of();
    private int searchAgain;
    private Player partner;
    /** Le geste en cours, et rien d'autre ne le vaut. */
    Object task;
    /** Le geste en cours finit à ce tick. */
    long busy;
    /** Ce qu'il fait, tel qu'on le lit : « à la barre ». */
    String doing = "";

    public Shipmate(EntityType<? extends Shipmate> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.ATTACK_DAMAGE, 2);
    }

    /** Il en faut plus pour abattre un sabreur. */
    static float health(Duty duty) {
        return duty == Duty.SABREUR ? 30 : 20;
    }

    /** Le met à bord, sur cette case. */
    static Shipmate board(ServerLevel level, ShipDeck deck, UUID captain, Hand hand, Cell at) {
        Shipmate one = HandsRegistry.SHIPMATE.get().create(level);
        if (one == null) {
            return null;
        }
        one.captain = captain;
        one.hand = hand;
        one.entityData.set(LOOK, hand.attire.id());
        one.setCustomName(Component.literal(hand.title()));
        one.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health(hand.duty));
        one.setHealth(Math.max(1, hand.health));
        Item tool = switch (hand.duty) {
            case SABREUR -> Items.IRON_SWORD;
            case CHARPENTIER -> Items.IRON_AXE;
            case GABIER -> Items.LEAD;
            case CANONNIER -> GunneryRegistry.POWDER.get();
            case TIMONIER -> Items.AIR;
        };
        one.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(tool));
        Vector3d world = deck.ship.getTransform().getShipToWorld()
            .transformPosition(new Vector3d(at.x() + 0.5, deck.height(at), at.z() + 0.5));
        one.moveTo(world.x, world.y, world.z, deck.ahead.toYRot(), 0);
        if (!level.addFreshEntity(one)) {
            return null;
        }
        one.stand(deck, at);
        return one;
    }

    /** Le pose d'un coup sur une case de ce pont : à l'embarquement, et quand il saute à l'abordage. */
    void stand(ShipDeck deck, Cell at) {
        Perch perch = HandsRegistry.PERCH.get().create(level());
        if (perch == null) {
            return;
        }
        perch.setPos(at.x() + 0.5, deck.height(at), at.z() + 0.5);
        level().addFreshEntity(perch);
        Entity left = getVehicle();
        startRiding(perch, true);
        if (left != null) {
            left.discard();
        }
        this.deck = deck;
        this.at = at;
        goal = at;
        path = List.of();
    }

    /** Vrai s'il est à bord de ce navire. */
    public boolean serves(long ship) {
        return deck != null && deck.ship.getId() == ship;
    }

    Hand hand() {
        return hand;
    }

    UUID captain() {
        return captain;
    }

    /** Le pont où il se trouve, qui n'est pas toujours celui de son navire. */
    ShipDeck deck() {
        return deck;
    }

    Cell cell() {
        return at;
    }

    // ------------------------------------------------------------------ marcher

    /**
     * L'envoie près de là.
     *
     * @return vrai une fois arrivé, ou aussi près qu'il peut
     */
    boolean near(ShipDeck now, Cell to, double reach) {
        deck = now;
        if (to.distance(at) <= reach && path.isEmpty()) {
            return true;
        }
        if (!to.equals(goal) || path.isEmpty()) {
            goal = to;
            if (tickCount < searchAgain) {
                return false;
            }
            List<Cell> way = DeckWalk.path(deck, at, to, reach);
            if (way == null) {
                searchAgain = tickCount + 20; // chercher partout pour rien coûte cher
                return false;
            }
            path = new ArrayList<>(way);
        }
        return path.isEmpty();
    }

    boolean isMarching() {
        return !path.isEmpty();
    }

    /** Un pas, à chaque tick. */
    private void step() {
        if (!(getVehicle() instanceof Perch perch) || deck == null) {
            return;
        }
        if (path.isEmpty()) {
            return;
        }
        Cell next = path.get(0);
        if (!DeckWalk.stands(deck, next)) {
            path = List.of(); // une brèche s'est ouverte devant lui : il cherchera un autre chemin
            return;
        }
        Vec3 to = new Vec3(next.x() + 0.5, deck.height(next), next.z() + 0.5);
        Vec3 way = to.subtract(perch.position());
        if (way.length() <= PACE) {
            perch.setPos(to);
            at = next;
            path.remove(0);
        } else {
            perch.setPos(perch.position().add(way.scale(PACE / way.length())));
            if (way.horizontalDistance() > 0.05) {
                face((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90, 0);
            }
        }
    }

    // ------------------------------------------------------------------ regarder

    /** Dans le repère du navire, comme tout passager. */
    void face(float yaw, float pitch) {
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        setXRot(pitch);
    }

    void face(Direction way) {
        face(way.toYRot(), 0);
    }

    /** Se tourne vers un bloc du navire. */
    void face(BlockPos block) {
        face(new Vec3(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5));
    }

    private void face(Vec3 there) {
        Entity perch = getVehicle();
        if (perch != null) {
            Vec3 way = there.subtract(perch.position().add(0, getEyeHeight(), 0));
            if (way.horizontalDistance() > 0.05) {
                face((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90,
                    (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
            }
        }
    }

    /** Se tourne vers quelqu'un du monde. */
    void face(Entity one) {
        if (deck != null) {
            Vector3d there = deck.ship.getTransform().getWorldToShip()
                .transformPosition(new Vector3d(one.getX(), one.getEyeY(), one.getZ()));
            face(new Vec3(there.x, there.y, there.z));
        }
    }

    // ------------------------------------------------------------------ vivre

    @Override
    protected void customServerAiStep() {
        if (hand == null || !(getVehicle() instanceof Perch)) {
            discard(); // invoqué à la main, ou sans place : il n'est de nulle part
            return;
        }
        if (partner != null && (partner.isRemoved() || !partner.isAlive() || !hears(partner))) {
            partner = null;
        }
        if (attentive()) {
            face(partner);
        } else {
            step();
        }
        if (tickCount % 100 == 0) {
            heal(1);
        }
        hand.health = getHealth();
    }

    /** Vrai quand on lui parle de près : il s'arrête. De loin, il répond en travaillant. */
    boolean attentive() {
        return partner != null && distanceToSqr(partner) < 36;
    }

    @Override
    public Attire attire() {
        return Attire.byId(entityData.get(LOOK)).orElseGet(() -> new Attire(Garb.MATELOT, false, 0));
    }

    @Override
    public void listenTo(Player player) {
        partner = player;
    }

    @Override
    public boolean listensTo(Player player) {
        return partner == player;
    }

    @Override
    public void spokenTo() {
        // Le serveur le tourne déjà vers celui qui lui parle.
    }

    @Override
    public boolean hears(Player player) {
        return distanceToSqr(player) <= EARSHOT * EARSHOT;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand side) {
        if (side == InteractionHand.MAIN_HAND && player instanceof ServerPlayer one && hand != null) {
            HandsTalk.open(one, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Ni la coque, ni l'eau de cale, ni son propre bord ne le blessent. */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FALL) || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.DROWN) || captain == null) {
            return !source.is(DamageTypes.GENERIC_KILL);
        }
        if (source.getEntity() instanceof ServerPlayer player) {
            return ours(player) || deck != null && Hands.sheltered(deck);
        }
        return source.getEntity() instanceof Shipmate || super.isInvulnerableTo(source);
    }

    /** Un joueur se met à couvert, lui reste à son poste : un boulet le blesse, il faut le toucher plusieurs fois. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, source.getDirectEntity() instanceof CannonballEntity ? Math.min(amount, BALL) : amount);
    }

    /** Vrai pour son capitaine et ceux de son équipage. */
    boolean ours(ServerPlayer player) {
        return player.getUUID().equals(captain)
            || CrewLedger.of(player.server).roster().together(player.getUUID(), captain);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel && hand != null) {
            Hands.lost(this, source);
        }
    }

    /** Frappe, au nom de son capitaine : la prime et le butin sont à lui. */
    void strike(LivingEntity foe, float blow) {
        face(foe);
        swing(InteractionHand.MAIN_HAND);
        ServerPlayer master = getServer().getPlayerList().getPlayer(captain);
        if (master != null) {
            foe.setLastHurtByPlayer(master);
        }
        foe.hurt(damageSources().mobAttack(this), blow);
    }

    /** Ses jambes suivent sa marche sur le pont, pas l'erre du navire. */
    @Override
    public void calculateEntityAnimation(boolean flying) {
        if (getVehicle() instanceof Perch perch) {
            updateWalkAnimation((float) perch.stride());
        } else {
            super.calculateEntityAnimation(flying);
        }
    }

    @Override
    public double getMyRidingOffset() {
        return 0;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return vehicle instanceof Perch;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void dropAllDeathLoot(DamageSource source) {
        // Ce qu'il tient n'est que pour l'allure.
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LOOK, "");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Occupation", doing); // jamais relu : pour l'essai
    }
}

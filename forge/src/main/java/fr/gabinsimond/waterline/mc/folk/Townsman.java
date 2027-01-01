package fr.gabinsimond.waterline.mc.folk;

import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * Un habitant : la vie d'un villageois de Minecraft (il travaille, se promène, dort), et l'allure d'un pirate, d'un
 * corsaire ou d'un marchand.
 */
public class Townsman extends Villager implements Speaker {

    private static final EntityDataAccessor<String> LOOK =
        SynchedEntityData.defineId(Townsman.class, EntityDataSerializers.STRING);
    private static final String KEPT = "Allure";

    /** À cette distance, celui qui ne marche pas tourne la tête vers le passant. */
    private static final double NOTICE = 7;

    private Player partner;

    /** Côté client : le dernier tick où l'on avait sa fenêtre ouverte. */
    private int spokenAt = -100;

    /** Celui qui flâne : où est sa place, et jusqu'où il s'en éloigne. Zéro pour un habitant qui vit en villageois. */
    private final Stroll stroll = new Stroll(this);

    public Townsman(EntityType<? extends Townsman> type, Level level) {
        super(type, level);
    }

    /** Il se promène autour de sa place, sans métier, ni lit, ni cloche à aller voir. */
    public void stroll(BlockPos home, int leash) {
        setNoAi(false);
        stroll.around(home, leash);
    }

    public boolean strolls() {
        return stroll.on();
    }

    /** Sans personne pour le voir, un flâneur ne coûte pas plus qu'une statue. */
    @Override
    public boolean isEffectiveAi() {
        return super.isEffectiveAi() && !(stroll != null && stroll.dozes());
    }

    /** Il ne saute pas d'un quai qu'il ne saurait pas remonter. */
    @Override
    public int getMaxFallDistance() {
        return stroll.on() ? 1 : super.getMaxFallDistance();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LOOK, "");
    }

    /** L'habille, et lui met en main ce qui va avec. */
    public void wear(Attire attire) {
        entityData.set(LOOK, attire.id());
        Item tool = switch (attire.garb()) {
            case GARDE -> Items.IRON_SWORD;
            case PIRATE -> attire.face() % 2 == 0 ? Items.IRON_SWORD : Items.AIR;
            case PECHEUR -> Items.FISHING_ROD;
            case PAYSAN -> Items.IRON_HOE;
            case CHARPENTIER -> Items.IRON_AXE;
            default -> Items.AIR;
        };
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(tool));
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    @Override
    public Attire attire() {
        return Attire.byId(entityData.get(LOOK)).orElseGet(() -> new Attire(Garb.MATELOT, false, 0));
    }

    /** Un villageois posé par une version d'avant devient un habitant, sans rien perdre de ce qu'il sait. */
    public static void replace(Villager old, Attire attire) {
        ServerLevel level = (ServerLevel) old.level();
        Townsman one = FolkRegistry.TOWNSMAN.get().create(level);
        if (one == null) {
            return;
        }
        CompoundTag tag = old.saveWithoutId(new CompoundTag());
        tag.remove("UUID");
        one.load(tag);
        one.wear(attire);
        old.discard();
        level.addFreshEntity(one);
    }

    // ------------------------------------------------------------------ écouter

    @Override
    public void listenTo(Player player) {
        partner = player;
        if (player != null && isSleeping()) {
            stopSleeping();
        }
    }

    @Override
    public boolean listensTo(Player player) {
        return partner == player;
    }

    @Override
    public boolean hears(Player player) {
        return distanceToSqr(player) <= Talk.REACH * Talk.REACH;
    }

    @Override
    protected void customServerAiStep() {
        // Penser comme un villageois coûte cher, et l'île de départ a près de deux cents habitants.
        if (!stroll.on()) {
            super.customServerAiStep();
        } else if (partner == null) {
            stroll.tick();
        }
        if (partner == null) {
            return;
        }
        if (partner.isRemoved() || !partner.isAlive() || distanceToSqr(partner) > Talk.REACH * Talk.REACH) {
            partner = null;
            return;
        }
        getNavigation().stop();
        getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        getLookControl().setLookAt(partner);
    }

    /** Ceux qui ne marchent ni ne pensent suivent quand même le passant des yeux : cela ne coûte qu'au client. */
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && stroll.on()) {
            stroll.watch();
        }
        if (!level().isClientSide || !isNoAi()) {
            return;
        }
        Player near = level().getNearestPlayer(this, NOTICE);
        float yaw = getYRot();
        float pitch = 0;
        if (near != null) {
            double dx = near.getX() - getX();
            double dz = near.getZ() - getZ();
            float to = (float) Math.toDegrees(Mth.atan2(dz, dx)) - 90;
            // Personne ne regarde derrière soi, sauf si l'on nous parle : alors on se retourne, et le corps suit.
            if (tickCount - spokenAt < 5 || Math.abs(Mth.wrapDegrees(to - yaw)) < 110) {
                yaw = to;
                pitch = (float) -Math.toDegrees(Mth.atan2(near.getEyeY() - getEyeY(), Math.hypot(dx, dz)));
            }
        }
        yHeadRot = Mth.approachDegrees(yHeadRot, yaw, 9);
        setXRot(Mth.approachDegrees(getXRot(), pitch, 5));
    }

    @Override
    public void spokenTo() {
        spokenAt = tickCount;
    }

    // ------------------------------------------------------------------ ne pas être un villageois

    /** On lui parle par {@link Talk} ; il ne commerce pas contre des émeraudes. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void thunderHit(ServerLevel level, LightningBolt bolt) {
        // Pas de sorcière au port.
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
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
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString(KEPT, entityData.get(LOOK));
        stroll.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(LOOK, tag.getString(KEPT));
        stroll.load(tag);
    }
}

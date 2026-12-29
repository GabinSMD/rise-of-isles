package fr.gabinsimond.waterline.mc.quest;

import fr.gabinsimond.waterline.core.quest.Quest.Kind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Place;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Prey;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Scene;
import fr.gabinsimond.waterline.mc.quest.QuestBook.Tale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les bêtes des quêtes. Elles n'existent que tant qu'un joueur qui les cherche est dans le coin : l'île reste sûre pour
 * les autres, et rien ne se garde avec la sauvegarde. Elles ne laissent ni butin ni expérience, donc rien à moissonner.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Hunts {

    private static final String TALE = "waterline_quete";
    private static final String GOAL = "waterline_but";

    /** Assez loin pour ne pas les voir apparaître dans une pièce, assez près pour ne pas les faire vivre sans témoin. */
    private static final double NEAR = 32;
    private static final double SHARED = 24;
    private static final double GONE = 56;
    private static final int LEASH = 10;

    private Hunts() {}

    /** Une bête de plus s'il en manque autour de ce joueur. Appelé une fois par seconde. */
    static void stock(ServerPlayer player, Tale tale, Scene scene) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < scene.preys().size(); i++) {
            Prey prey = scene.preys().get(i);
            Place place = prey.place();
            int left = Quests.log(player).left(tale.quest(), i);
            if (left == 0 || place.at().distToCenterSqr(player.position()) > NEAR * NEAR) {
                continue;
            }
            int goal = i;
            int alive = level.getEntitiesOfClass(Mob.class, new AABB(place.at()).inflate(place.radius() + LEASH + 4),
                one -> one.isAlive() && isPrey(one, tale, goal)).size();
            if (alive < Math.min(prey.crowd(), left)) {
                release(level, tale, i, prey);
            }
        }
    }

    private static void release(ServerLevel level, Tale tale, int goal, Prey prey) {
        if (!(prey.type().create(level) instanceof Mob one)) {
            return;
        }
        if (one instanceof Crab crab) {
            crab.grow(prey.size());
        }
        BlockPos at = spot(level, one, prey.place());
        one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        one.getPersistentData().putString(TALE, tale.quest().id());
        one.getPersistentData().putInt(GOAL, goal);
        one.setCustomName(Component.literal(prey.name()));
        one.setCustomNameVisible(prey.caught());
        one.setPersistenceRequired();
        one.restrictTo(prey.place().at(), prey.place().radius() + 2);
        if (prey.caught()) {
            one.setInvulnerable(true);
        }
        level.addFreshEntity(one);
        level.sendParticles(ParticleTypes.POOF, one.getX(), one.getY() + 0.3, one.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
    }

    /** Un endroit où tenir debout, au même étage. À défaut, le point donné. */
    private static BlockPos spot(ServerLevel level, Mob one, Place place) {
        RandomSource random = level.random;
        for (int attempt = 0; attempt < 24; attempt++) {
            int r = place.radius();
            BlockPos at = place.at().offset(random.nextInt(2 * r + 1) - r, 2, random.nextInt(2 * r + 1) - r);
            for (int down = 0; down < 5; down++, at = at.below()) {
                one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                        && level.noCollision(one) && level.getFluidState(at).isEmpty()) {
                    return at;
                }
            }
        }
        return place.at();
    }

    private static boolean isPrey(Entity one, Tale tale, int goal) {
        CompoundTag data = one.getPersistentData();
        return data.getString(TALE).equals(tale.quest().id()) && data.getInt(GOAL) == goal;
    }

    private static boolean isPrey(Entity one) {
        return one.getPersistentData().contains(TALE);
    }

    // ------------------------------------------------------------------ ce qui leur arrive

    /** Abattue par un joueur, elle compte pour tous ceux du coin qui la cherchent. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (isPrey(event.getEntity()) && event.getEntity() instanceof Mob one
                && one.getKillCredit() instanceof ServerPlayer && one.level() instanceof ServerLevel level) {
            level.players().stream().filter(near -> near.distanceToSqr(one) < SHARED * SHARED).toList()
                .forEach(near -> credit(near, one));
        }
    }

    private static boolean credit(ServerPlayer player, Mob one) {
        String id = one.getPersistentData().getString(TALE);
        int goal = one.getPersistentData().getInt(GOAL);
        for (Tale tale : Quests.tales(player)) {
            if (tale.quest().id().equals(id) && Quests.scene(player, tale, Kind.CHASSER) != null
                    && Quests.log(player).left(tale.quest(), goal) > 0) {
                Quests.count(player, tale, goal);
                return true;
            }
        }
        return false;
    }

    /** Celle qu'on rapporte vivante. */
    @SubscribeEvent
    public static void onCatch(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isPrey(event.getTarget())
                || !(event.getTarget() instanceof Mob one)) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND && one.isInvulnerable() && one.isAlive() && credit(player, one)) {
            player.displayClientMessage(Component.literal(one.getName().getString() + " : attrapée !"), true);
            player.serverLevel().sendParticles(ParticleTypes.POOF, one.getX(), one.getY() + 0.3, one.getZ(), 10,
                0.2, 0.2, 0.2, 0.02);
            player.level().playSound(null, one, SoundEvents.CHICKEN_EGG, SoundSource.NEUTRAL, 1, 1);
            one.discard();
        }
    }

    /** Une fois par seconde : rester chez soi, s'en prendre à qui la cherche, disparaître quand il n'y a plus personne. */
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob one) || one.tickCount % 20 != 0
                || !(one.level() instanceof ServerLevel level) || !isPrey(one)) {
            return;
        }
        boolean sought = level.players().stream().anyMatch(near -> near.distanceToSqr(one) < GONE * GONE && seeks(near, one));
        if (!sought || one.hasRestriction()
                && one.getRestrictCenter().distSqr(one.blockPosition()) > Math.pow(one.getRestrictRadius() + LEASH, 2)) {
            one.discard();
            return;
        }
        if (one instanceof Wolf wolf && !wolf.isInvulnerable() && wolf.getTarget() == null) {
            level.players().stream().filter(near -> near.distanceToSqr(one) < 144 && seeks(near, one)
                && !near.isCreative() && !near.isSpectator()).findFirst().ifPresent(near -> {
                    wolf.setRemainingPersistentAngerTime(400);
                    wolf.setPersistentAngerTarget(near.getUUID());
                    wolf.setTarget(near);
                });
        }
    }

    private static boolean seeks(ServerPlayer player, Mob one) {
        String id = one.getPersistentData().getString(TALE);
        return Quests.tales(player).stream().anyMatch(tale -> tale.quest().id().equals(id)
            && Quests.scene(player, tale, Kind.CHASSER) != null
            && Quests.log(player).left(tale.quest(), one.getPersistentData().getInt(GOAL)) > 0);
    }

    /** Vrai si cette bête peut s'en prendre à ce joueur : jamais à quelqu'un qui ne fait que passer. */
    static boolean minds(Mob one, ServerPlayer player) {
        return !isPrey(one) || seeks(player, one);
    }

    /** Relue d'un tronçon : celui qui la cherchait est peut-être parti depuis longtemps. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && isPrey(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (isPrey(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (isPrey(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}

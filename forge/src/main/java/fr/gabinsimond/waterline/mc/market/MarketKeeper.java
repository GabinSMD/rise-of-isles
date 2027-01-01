package fr.gabinsimond.waterline.mc.market;

import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.market.MarketStands.Stand;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Le marchand d'une île, derrière son comptoir, et la trêve autour de lui. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class MarketKeeper {

    private static final String TAG = "waterline_marchand";
    /** L'île de son marché. */
    private static final String ISLE = "waterline_marche";
    /** De combien il s'avance vers le client : on lui parle sans avoir à s'y coller. */
    private static final double LEAN = 0.2;

    /** Un prénom sur deux est celui d'une femme. */
    private static final List<String> NAMES = List.of("Corentin", "Maëlle", "Gildas", "Rozenn", "Barnabé", "Solène",
        "Tancrède", "Azénor", "Hippolyte", "Perrine", "Yvon", "Clervie");

    private MarketKeeper() {}

    // ------------------------------------------------------------------ être là

    static void attend(ServerLevel level, String isle, Stand stand) {
        BlockPos at = stand.keeper();
        if (!level.isPositionEntityTicking(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at))
                || !level.getEntitiesOfClass(Townsman.class, new AABB(at).inflate(2), MarketKeeper::ours).isEmpty()) {
            return;
        }
        Townsman one = FolkRegistry.TOWNSMAN.get().create(level);
        if (one == null) {
            return;
        }
        int dice = Math.floorMod(isle.hashCode(), NAMES.size() * Garb.FACES);
        boolean woman = dice % NAMES.size() % 2 == 1;
        float gaze = stand.front().toYRot();
        one.moveTo(at.getX() + 0.5 + LEAN * stand.front().getStepX(), at.getY(),
            at.getZ() + 0.5 + LEAN * stand.front().getStepZ(), gaze, 0);
        one.setYHeadRot(gaze);
        one.setYBodyRot(gaze);
        one.wear(new Attire(Garb.MARCHAND, woman, dice / NAMES.size()));
        one.setCustomName(Component.literal(NAMES.get(dice % NAMES.size()) + (woman ? ", marchande" : ", marchand")));
        one.setInvulnerable(true);
        one.setPersistenceRequired();
        one.setNoAi(true); // il garde son comptoir
        one.addTag(TAG);
        one.getPersistentData().putString(ISLE, isle);
        level.addFreshEntity(one);
    }

    static void leave(ServerLevel level, Stand stand) {
        level.getEntitiesOfClass(Townsman.class, new AABB(stand.keeper()).inflate(4), MarketKeeper::ours)
            .forEach(Entity::discard);
    }

    private static boolean ours(Entity entity) {
        return entity instanceof Townsman && entity.getTags().contains(TAG);
    }

    /** Son marché a été démonté pendant qu'il dormait au loin : il s'en va à son réveil. */
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().tickCount % 20 == 0 && event.getEntity().level() instanceof ServerLevel level
                && ours(event.getEntity()) && !MarketStands.of(level.getServer())
                    .stand(event.getEntity().getPersistentData().getString(ISLE))
                    .filter(stand -> stand.covers(level, event.getEntity().blockPosition())).isPresent()) {
            event.getEntity().discard();
        }
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && ours(event.getEntityMounting())) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ parler

    @SubscribeEvent
    public static void onTalk(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ours(event.getTarget())) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getTarget() instanceof Townsman one) {
            talk(player, one);
        }
    }

    /** Un clic sur le comptoir ou les étalages vaut un clic sur lui. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKnock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSecondaryUseActive()
                || !MarketStands.holds(player.serverLevel(), event.getPos())) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            player.level().getEntitiesOfClass(Townsman.class, new AABB(player.blockPosition()).inflate(Talk.REACH - 1),
                MarketKeeper::ours).stream().filter(one -> one.hears(player)).findFirst().ifPresent(one -> talk(player, one));
        }
    }

    private static void talk(ServerPlayer player, Townsman one) {
        Talk.show(player, one, Markets.page(player, one.getPersistentData().getString(ISLE)));
    }

    // ------------------------------------------------------------------ la trêve

    /** On y vient de loin avec sa cargaison : autour d'un marché ouvert, on ne se bat pas. En mer, si. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof ServerPlayer other
                && other != player && (truce(player) || truce(other))) {
            other.displayClientMessage(Component.literal("Trêve du marché : pas de sang ici."), true);
            event.setCanceled(true);
        }
    }

    private static boolean truce(ServerPlayer player) {
        int reach = MarketSettings.TRUCE.get();
        Optional<String> isle = reach == 0 ? Optional.empty()
            : MarketStands.around(player.serverLevel(), player.blockPosition(), reach);
        return isle.filter(id -> MarketStands.open(player.server, id)).isPresent();
    }
}

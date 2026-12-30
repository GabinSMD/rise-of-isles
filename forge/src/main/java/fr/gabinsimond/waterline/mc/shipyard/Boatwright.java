package fr.gabinsimond.waterline.mc.shipyard;

import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import fr.gabinsimond.waterline.core.shipyard.Blueprint;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.shipyard.Stalls.Place;
import fr.gabinsimond.waterline.mc.shipyard.Stalls.Stand;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Le charpentier de marine, derrière son étal : on lui parle, et il montre ses navires. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Boatwright {

    private static final String TAG = "waterline_charpentier";

    /** De combien il s'avance vers le client, en blocs. */
    private static final double LEAN = 0.2;
    /** La place où il est né : si l'étal bouge, il s'en va. */
    private static final String POST = "waterline_etal";

    private Boatwright() {}

    private static String name(Place place) {
        return switch (place) {
            case BRAISE -> "Goulven";
            case GALET -> "Enora";
            case DEPART -> "Mathurin";
        } + ", navires à vendre";
    }

    private static Attire look(Place place) {
        return new Attire(Garb.CHARPENTIER, place == Place.GALET, switch (place) {
            case BRAISE -> 2;
            case GALET -> 0;
            case DEPART -> 3;
        });
    }

    // ------------------------------------------------------------------ être là

    /** Quelqu'un derrière chaque étal, dès que ses environs sont en mémoire. */
    static void attend(ServerLevel level, Place place, Stand stand) {
        BlockPos at = stand.keeper();
        if (!level.isPositionEntityTicking(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at))
                || !level.getEntitiesOfClass(Townsman.class, new AABB(at).inflate(2), Boatwright::ours).isEmpty()) {
            return;
        }
        Townsman one = FolkRegistry.TOWNSMAN.get().create(level);
        if (one == null) {
            return;
        }
        float gaze = stand.front().toYRot();
        // Accoudé au comptoir : on lui parle sans avoir à s'y coller.
        one.moveTo(at.getX() + 0.5 + LEAN * stand.front().getStepX(), at.getY(),
            at.getZ() + 0.5 + LEAN * stand.front().getStepZ(), gaze, 0);
        one.setYHeadRot(gaze);
        one.setYBodyRot(gaze);
        one.setVillagerData(new VillagerData(VillagerType.byBiome(level.getBiome(at)), VillagerProfession.MASON, 2));
        one.wear(look(place));
        one.setCustomName(Component.literal(name(place)));
        one.setInvulnerable(true);
        one.setPersistenceRequired();
        one.setNoAi(true); // il garde son étal
        one.addTag(TAG);
        one.getPersistentData().putLong(POST, at.asLong());
        level.addFreshEntity(one);
    }

    /** L'étal est démonté : son marchand s'en va avec lui. S'il est loin de tout, il s'en ira à son réveil. */
    static void leave(ServerLevel level, Stand stand) {
        level.getEntitiesOfClass(Townsman.class, new AABB(stand.keeper()).inflate(4), Boatwright::ours)
            .forEach(Entity::discard);
    }

    static boolean ours(Entity entity) {
        return entity instanceof Townsman && entity.getTags().contains(TAG);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity().tickCount % 20 != 0 || !(event.getEntity().level() instanceof ServerLevel level)
                || !ours(event.getEntity())) {
            return;
        }
        long post = event.getEntity().getPersistentData().getLong(POST);
        Stalls stalls = Stalls.of(level.getServer());
        for (Place place : Place.values()) {
            if (stalls.stand(place).filter(stand -> stand.keeper().asLong() == post).isPresent()) {
                return;
            }
        }
        event.getEntity().discard();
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
            Talk.show(player, one, page(player, greeting(player)));
        }
    }

    /** Un clic sur l'étal vaut un clic sur lui : comptoir, barils et outils sont à son usage. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKnock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSecondaryUseActive()
                || !Stalls.holds(player.serverLevel(), event.getPos())) {
            return;
        }
        List<Townsman> keepers = player.level().getEntitiesOfClass(Townsman.class,
            new AABB(player.blockPosition()).inflate(Talk.REACH - 1), Boatwright::ours);
        if (keepers.isEmpty() || event.getPos().getY() < keepers.get(0).getBlockY()) {
            return; // personne, ou le plancher
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND) {
            Talk.show(player, keepers.get(0), page(player, greeting(player)));
        }
    }

    private static String greeting(ServerPlayer player) {
        ShipyardLedger ledger = ShipyardLedger.of(player.server);
        for (Blueprint plan : Blueprint.values()) {
            if (ledger.owns(player.getUUID(), plan)) {
                return "Te revoilà ! Un autre plan, ou un navire à remplacer ?";
            }
        }
        return "Tu cherches un navire ? J'en ai neuf, de la yole au galion. Regarde, tourne autour, ça ne coûte rien.";
    }

    private static Talk.Page page(ServerPlayer player, String said) {
        List<Talk.Reply> replies = new ArrayList<>();
        replies.add(new Talk.Reply("Voir les navires", true, who ->
            Shipyard.open(who).done() ? null : page(who, "Mes gars sont partis. Reviens plus tard.")));
        replies.add(Talk.ask("Comment ça marche ?", who -> page(who, "Tu achètes le plan une fois, il est à toi. "
            + "Ensuite tu paies chaque construction, et le navire t'attend à l'ancre.")));
        replies.add(Talk.ask("Lequel choisir ?", who -> page(who, "Seul, la yole ou la pinasse. À deux ou trois, le sloop. "
            + "Le brick pour le commerce. La frégate et le galion demandent un équipage.")));
        replies.add(Talk.bye());
        return new Talk.Page(said, replies);
    }
}

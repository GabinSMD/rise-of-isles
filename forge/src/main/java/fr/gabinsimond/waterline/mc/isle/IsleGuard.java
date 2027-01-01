package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Conquest;
import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.core.crew.Crew;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import fr.gabinsimond.waterline.mc.world.ArchipelWorld;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Une île tenue n'obéit qu'à son équipage, jusqu'au dernier bloc de ses eaux et pas un de plus.
 *
 * <p>La bataille ouvre une brèche : ses deux camps y cassent ce qui a été bâti et vident les coffres.
 * Le sol, lui, ne se creuse pas, sinon une île prise trois fois serait un champ de ruines. Une île
 * libre est à tout le monde. Les quais suivent {@link HavenGuard}, les navires ne sont pas des îles.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class IsleGuard {

    private IsleGuard() {}

    // ------------------------------------------------------------------ qui peut quoi

    /** L'île tenue qui protège ce bloc, ou {@code null}. */
    private static Isle guarding(ServerLevel level, BlockPos pos) {
        IsleLedger ledger = IsleLedger.of(level.getServer());
        Isle isle = ledger.isleAt(level, pos);
        return isle != null && ConquestSettings.PROTECTED.get()
            && ledger.conquest().holdOf(isle.id()).isPresent()
            && VSGameUtilsKt.getShipManagingPos(level, pos) == null
            && !HavenGuard.inHaven(level, pos) ? isle : null;
    }

    private static int crewOf(MinecraftServer server, UUID player) {
        return player == null ? 0
            : CrewLedger.of(server).roster().of(player).map(Crew::id).orElse(0);
    }

    /** Vrai si le joueur est chez lui en ce bloc, bataille ou pas. */
    public static boolean atHome(ServerPlayer player, BlockPos pos) {
        Isle isle = player.hasPermissions(2) ? null : guarding(player.serverLevel(), pos);
        return isle == null || conquest(player.server).atHome(isle.id(),
            crewOf(player.server, player.getUUID()));
    }

    /** Vrai pour qui est sur une île de son équipage, hors bataille : là, personne ne lui fait les poches. */
    public static boolean sheltered(ServerPlayer player) {
        Isle isle = guarding(player.serverLevel(), player.blockPosition());
        return isle != null && !conquest(player.server).embattled(isle.id())
            && conquest(player.server).atHome(isle.id(), crewOf(player.server, player.getUUID()));
    }

    private static boolean fights(ServerPlayer player, BlockPos pos) {
        Isle isle = guarding(player.serverLevel(), pos);
        return isle != null && conquest(player.server).fights(isle.id(),
            crewOf(player.server, player.getUUID()));
    }

    /** Vrai si le boulet de ce canonnier peut casser ce bloc du monde. */
    public static boolean mayShell(ServerLevel level, BlockPos pos, UUID gunner) {
        if (!ConquestSettings.CANNONS.get()) {
            return false;
        }
        Isle isle = IsleLedger.of(level.getServer()).isleAt(level, pos);
        return isle != null && conquest(level.getServer()).fights(isle.id(),
            crewOf(level.getServer(), gunner)) && !inGround(level, pos);
    }

    /** Seul un monde Rise of Isles sait où finit son sol ; ailleurs, tout passe pour bâti. */
    private static boolean inGround(ServerLevel level, BlockPos pos) {
        return level.dimension() == Level.OVERWORLD && ArchipelWorld.of(level.getServer())
            .filter(world -> world.inGround(pos.getX(), pos.getY(), pos.getZ())).isPresent();
    }

    private static Conquest conquest(MinecraftServer server) {
        return IsleLedger.of(server).conquest();
    }

    /** Vrai, et dit pourquoi, si ce joueur n'a rien à faire à ce bloc. */
    private static boolean refused(Entity who, BlockPos pos) {
        if (!(who instanceof ServerPlayer player) || atHome(player, pos) || fights(player, pos)) {
            return false;
        }
        tell(player, "Cette île est à un autre équipage.");
        return true;
    }

    private static void tell(ServerPlayer player, String why) {
        player.displayClientMessage(Component.literal(why), true);
    }

    // ------------------------------------------------------------------ blocs

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getState().is(PortRegistry.CRATE.get())) {
            return; // une caisse se reprend partout, comme à quai
        }
        if (refused(event.getPlayer(), event.getPos())) {
            event.setCanceled(true);
        } else if (event.getPlayer() instanceof ServerPlayer player && !atHome(player, event.getPos())
                && inGround(player.serverLevel(), event.getPos())) {
            tell(player, "Le sol de l'île ne se creuse pas : seuls les bâtiments tombent.");
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        boolean refused = event instanceof BlockEvent.EntityMultiPlaceEvent many
            ? many.getReplacedBlockSnapshots().stream()
                .anyMatch(snapshot -> refused(event.getEntity(), snapshot.getPos()))
            : !event.getPlacedBlock().is(PortRegistry.CRATE.get())
                && refused(event.getEntity(), event.getPos());
        if (refused) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBucket(FillBucketEvent event) {
        if (event.getTarget() instanceof BlockHitResult hit && (refused(event.getEntity(), hit.getBlockPos())
                || refused(event.getEntity(), hit.getBlockPos().relative(hit.getDirection())))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (refused(event.getEntity(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (closed(state) && refused(player, pos)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** Une fois tous les refus passés : on note le coffre tel qu'il est avant qu'on y prenne rien. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpening(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerLevel level = player.serverLevel();
            BlockPos pos = event.getPos();
            BlockState state = level.getBlockState(pos);
            if (state.hasBlockEntity()) {
                IsleJournal.beforeOpening(level, pos);
                if (state.getBlock() instanceof ChestBlock
                        && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                    IsleJournal.beforeOpening(level, pos.relative(ChestBlock.getConnectedDirection(state)));
                }
            }
        }
    }

    /** Ce qu'on n'ouvre pas chez les autres. Une caisse, un tableau ou un mât restent à tous. */
    private static boolean closed(BlockState state) {
        return state.hasBlockEntity() && !state.is(PortRegistry.CRATE.get())
                && !state.is(PortRegistry.BOARD.get())
            || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS)
            || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.BUTTONS)
            || state.getBlock() instanceof LeverBlock || state.is(WaterlineBlocks.HELM.get());
    }

    // ------------------------------------------------------------------ explosions

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity author = event.getExplosion().getIndirectSourceEntity();
        event.getAffectedBlocks().removeIf(pos -> spared(level, pos, author));
        event.getAffectedEntities().removeIf(entity -> ornament(entity)
            && guarding(level, entity.blockPosition()) != null
            && !(author instanceof ServerPlayer player && atHome(player, entity.blockPosition())));
    }

    private static boolean spared(ServerLevel level, BlockPos pos, Entity author) {
        Isle isle = guarding(level, pos);
        if (isle == null || author instanceof ServerPlayer player && atHome(player, pos)) {
            return false;
        }
        return !conquest(level.getServer()).embattled(isle.id()) || inGround(level, pos);
    }

    // ------------------------------------------------------------------ cadres, tableaux et présentoirs

    /** Même en bataille : ce ne sont pas des blocs, le journal ne saurait pas les rendre. */
    private static boolean ornament(Entity entity) {
        return entity instanceof HangingEntity || entity instanceof ArmorStand;
    }

    private static boolean kept(Entity who, Entity target) {
        if (!(who instanceof ServerPlayer player) || !ornament(target)
                || atHome(player, target.blockPosition())) {
            return false;
        }
        tell(player, "Cette île est à un autre équipage.");
        return true;
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (kept(event.getEntity(), event.getTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTouch(PlayerInteractEvent.EntityInteract event) {
        if (kept(event.getEntity(), event.getTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTouch(PlayerInteractEvent.EntityInteractSpecific event) {
        if (kept(event.getEntity(), event.getTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit
                && kept(((Projectile) event.getProjectile()).getOwner(), hit.getEntity())) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
        }
    }
}

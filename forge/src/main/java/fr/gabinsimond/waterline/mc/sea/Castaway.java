package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.folk.Attire;
import fr.gabinsimond.waterline.core.folk.Garb;
import fr.gabinsimond.waterline.core.sea.Rendezvous;
import fr.gabinsimond.waterline.core.sea.SeaEvent;
import fr.gabinsimond.waterline.core.sea.Shoal;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewReport;
import fr.gabinsimond.waterline.mc.folk.FolkRegistry;
import fr.gabinsimond.waterline.mc.folk.Talk;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.link.HarbourLink;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le naufragé : seul sur un radeau, un feu allumé dont la fumée se voit de loin. Le premier qui lui parle le sauve, et
 * choisit : sa bourse tout de suite, ou l'endroit de son magot. Rien à combattre : un joueur seul y suffit.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class Castaway implements Affair {

    static final Castaway CALL = new Castaway();

    private static final String TAG = "waterline_rescape";
    private static final int HALF = 2;
    private static final List<String> NAMES = List.of("Yann le Malchanceux", "Gaspard Trois-Doigts",
        "Le vieux Corentin", "Anselme Bris-de-Lame", "Tugdual", "Barnabé l'Oublié");

    private Castaway() {}

    @Override
    public String title() {
        return "Naufragé en vue";
    }

    @Override
    public String told(Call call) {
        return call.name + " dérive sur un radeau, et on a vu sa fumée.";
    }

    @Override
    public String clue(Call call) {
        return "Cherchez une colonne de fumée";
    }

    @Override
    public String settle(ServerLevel level, SeaLedger ledger, Call call) {
        return "Un pêcheur a recueilli " + call.name + ". Son magot reste à qui le trouvera.";
    }

    @Override
    public Optional<Call> plan(ServerLevel level, Archipelago world, Random dice) {
        return Calls.seek(level, world, (x, z) -> Shoal.drifts(world::sounding, x, z), dice)
            .map(spot -> new Call(SeaEvent.RESCAPE, NAMES.get(dice.nextInt(NAMES.size())), level.getGameTime(), spot,
                Rendezvous.around(spot, SeaSettings.CALL_RADIUS.get(), dice)));
    }

    // ------------------------------------------------------------------ le radeau

    @Override
    public boolean build(ServerLevel level, SeaLedger ledger, Call call) {
        int x = call.spot.x();
        int z = call.spot.z();
        Townsman one = Ruin.loaded(level, x, z, HALF + 1) ? FolkRegistry.TOWNSMAN.get().create(level) : null;
        if (one == null) {
            return false;
        }
        Ruin.keep(level, ledger, new BlockPos(x - HALF, Ruin.SURFACE, z - HALF),
            new Vec3i(2 * HALF + 1, 8, 2 * HALF + 1));
        IsleJournal.unrecorded(() -> {
            raft(level, x, z);
            return null;
        });
        one.moveTo(x + 0.5, Ruin.SURFACE + 1, z + 1.5, 0, 0);
        one.wear(new Attire(Garb.VAGABOND, false, level.getRandom().nextInt(4)));
        one.setCustomName(Component.literal(call.name));
        one.setInvulnerable(true);
        one.setPersistenceRequired();
        one.setNoAi(true); // il finirait à l'eau
        one.addTag(TAG);
        level.addFreshEntity(one);
        Waterline.LOGGER.info("appel : {} attend sur son radeau en {}, {}", call.name, x, z);
        return true;
    }

    private static void raft(ServerLevel level, int x, int z) {
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                boolean corner = Math.abs(dx) == HALF && Math.abs(dz) == HALF;
                if (!corner || dx == dz) { // il en a déjà perdu des morceaux
                    Block wood = dx % 2 == 0 ? Blocks.STRIPPED_OAK_LOG : Blocks.SPRUCE_PLANKS;
                    Ruin.put(level, x + dx, Ruin.SURFACE, z + dz, wood == Blocks.STRIPPED_OAK_LOG
                        ? wood.defaultBlockState().setValue(BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.Z)
                        : wood.defaultBlockState());
                }
            }
        }
        // Du foin sous le feu : c'est lui qui fait monter la fumée si haut.
        Ruin.put(level, x + 1, Ruin.SURFACE, z - 1, Blocks.HAY_BLOCK);
        Ruin.put(level, x + 1, Ruin.SURFACE + 1, z - 1, Blocks.CAMPFIRE.defaultBlockState()
            .setValue(BlockStateProperties.LIT, true).setValue(BlockStateProperties.SIGNAL_FIRE, true));
        for (int up = 1; up <= 5; up++) {
            Ruin.put(level, x - 1, Ruin.SURFACE + up, z, Blocks.STRIPPED_OAK_LOG);
        }
        for (int[] rag : new int[][] {{1, 5}, {2, 5}, {1, 4}, {2, 4}, {2, 3}}) {
            Ruin.put(level, x - 1, Ruin.SURFACE + rag[1], z + rag[0], Blocks.WHITE_WOOL);
        }
        Ruin.put(level, x - 2, Ruin.SURFACE + 1, z - 1, Blocks.BARREL);
    }

    /** Il s'en va quand on lui a parlé : {@link #save}. */
    @Override
    public boolean over(ServerLevel level, SeaLedger ledger, Call call) {
        return false;
    }

    @Override
    public void tidy(ServerLevel level, Call call) {
        level.getEntitiesOfClass(Townsman.class, new AABB(new BlockPos(call.spot.x(), Ruin.SURFACE, call.spot.z()))
            .inflate(12), Castaway::ours).forEach(one -> {
                level.sendParticles(ParticleTypes.POOF, one.getX(), one.getY() + 1, one.getZ(), 20, 0.3, 0.6, 0.3, 0.02);
                one.discard();
            });
    }

    private static boolean ours(Entity entity) {
        return entity instanceof Townsman && entity.getTags().contains(TAG);
    }

    private static Call call(ServerLevel level) {
        Call call = SeaLedger.of(level.getServer()).call();
        return call != null && call.kind == SeaEvent.RESCAPE ? call : null;
    }

    /** Personne ne reste sur un radeau dont l'appel est fini, même si le serveur dormait. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level && ours(event.getEntity())
                && call(level) == null) {
            event.setCanceled(true);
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
        if (event.getHand() == InteractionHand.MAIN_HAND && !player.isSpectator()
                && event.getTarget() instanceof Townsman one && call(player.serverLevel()) != null) {
            Talk.show(player, one, new Talk.Page("Une voile ! Trois jours que je brûle mon radeau pour un peu de fumée.",
                List.of(new Talk.Reply("Monte à bord", true, Castaway::thanks), Talk.bye())));
        }
    }

    private static Talk.Page thanks(ServerPlayer player) {
        return new Talk.Page("Je te dois la vie. Il me reste une bourse, et un magot enterré que je ne reverrai pas. "
            + "Choisis.", List.of(
                Talk.ask("Ta bourse", who -> save(who, false)),
                Talk.ask("L'endroit de ton magot", who -> save(who, true))));
    }

    private static Talk.Page save(ServerPlayer player, boolean map) {
        ServerLevel level = player.serverLevel();
        Call call = call(level);
        if (call == null) {
            return null; // un autre l'a sauvé entre-temps
        }
        ItemStack chart = map ? Treasure.map(level, call.spot.x(), call.spot.z()).orElse(null) : null;
        if (chart != null) {
            if (!player.getInventory().add(chart)) {
                player.drop(chart, false);
            }
        } else {
            Goods.pay(player, SeaSettings.CASTAWAY_PURSE.get());
        }
        Seasons.share(player, Deed.RESCAPE);
        String news = player.getGameProfile().getName() + " a secouru " + call.name + ".";
        Calls.close(level, call);
        Calls.tell(level, news, ChatFormatting.GOLD);
        HarbourLink.tell(call.kind.id(), news, player.getUUID(), CrewReport.of(player.server, player.getUUID()));
        Waterline.LOGGER.info("appel : {} ({})", news, chart != null ? "carte" : "bourse");
        return null;
    }
}

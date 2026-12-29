package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.sea.Rendezvous.Spot;
import fr.gabinsimond.waterline.core.season.Deed;
import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.core.world.Archipelago;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.isle.IsleJournal;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.season.Seasons;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'épave au trésor : celle de Minecraft, mât debout, posée sur un haut-fond et gardée par des noyés.
 *
 * <p>Elle a trois coffres. Après en avoir ouvert un, un équipage attend avant le suivant : seul, on les a tous ; à
 * plusieurs, les autres ont leur chance, et le plus fort doit tenir la place. Une fois l'affaire finie, le fond
 * redevient ce qu'il était.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class SunkenWreck {

    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    /** Autour de la coque, on fauche les algues. */
    private static final int GLADE = 6;
    /** La tête du mât, bien au-dessus de l'eau, et la moitié de sa vergue. */
    private static final int MASTHEAD = Archipelago.SEA_LEVEL + 8;
    private static final int YARD = 4;
    /** Personne ne voit une épave s'effacer. */
    private static final double UNSEEN = 200;

    /** Ce qu'était le fond avant l'épave. @param due l'instant où le lui rendre, zéro tant que l'appel dure */
    record Ruin(BlockPos corner, CompoundTag before, long due) {

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("corner", corner.asLong());
            tag.put("before", before);
            tag.putLong("due", due);
            return tag;
        }

        static Ruin load(CompoundTag tag) {
            return new Ruin(BlockPos.of(tag.getLong("corner")), tag.getCompound("before"), tag.getLong("due"));
        }
    }

    /** L'instant où chaque équipage, ou chaque marin seul, peut ouvrir un autre coffre. */
    private static final Map<String, Long> BUSY = new HashMap<>();

    private SunkenWreck() {}

    static void forget() {
        BUSY.clear();
    }

    // ------------------------------------------------------------------ la poser, l'ôter

    /** Faux s'il faut réessayer : le fond n'est pas encore chargé. */
    static boolean build(ServerLevel level, SeaLedger ledger, Call call) {
        boolean worn = level.getRandom().nextBoolean();
        StructureTemplate template = level.getStructureManager()
            .get(new ResourceLocation("shipwreck/with_mast" + (worn ? "_degraded" : ""))).orElse(null);
        if (template == null) {
            Waterline.LOGGER.error("appel : l'épave de Minecraft manque");
            return false;
        }
        Spot spot = call.spot;
        Vec3i size = template.getSize();
        BlockPos corner = new BlockPos(spot.x() - size.getX() / 2, 0, spot.z() - size.getZ() / 2);
        int floor = level.getMinBuildHeight();
        for (int x : new int[] {0, size.getX() - 1}) {
            for (int z : new int[] {0, size.getZ() / 2, size.getZ() - 1}) {
                BlockPos at = corner.offset(x, 0, z);
                if (!level.isLoaded(at.offset(x == 0 ? -GLADE : GLADE, 0, z == 0 ? -GLADE : GLADE))) {
                    return false;
                }
                floor = Math.max(floor, level.getHeight(Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ()) - 1);
            }
        }
        BlockPos keel = corner.atY(floor);
        Vec3i tall = size.offset(2 * GLADE, Math.max(0, MASTHEAD + 2 - floor - size.getY()), 2 * GLADE);
        StructureTemplate before = new StructureTemplate();
        before.fillFromWorld(level, keel.offset(-GLADE, 0, -GLADE), tall, false, null);
        ledger.ruin(new Ruin(keel.offset(-GLADE, 0, -GLADE), before.save(new CompoundTag()), 0));

        Rotation turn = level.getRandom().nextBoolean() ? Rotation.NONE : Rotation.CLOCKWISE_180;
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(turn)
            .addProcessor(BlockIgnoreProcessor.STRUCTURE_AND_AIR);
        BlockPos origin = template.getZeroPositionWithTransform(keel, settings.getMirror(), turn);
        BoundingBox around = BoundingBox.fromCorners(keel.offset(-GLADE, 0, -GLADE), keel.offset(size).offset(GLADE - 1, -1, GLADE - 1));
        IsleJournal.unrecorded(() -> {
            mow(level, around);
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
            for (StructureTemplate.StructureBlockInfo mark : template.filterBlocks(origin,
                    new StructurePlaceSettings().setRotation(turn), Blocks.STRUCTURE_BLOCK)) {
                BlockPos chest = mark.pos().below(); // c'est ainsi que Minecraft marque ses coffres
                if (!level.getBlockState(chest).is(Blocks.CHEST)) {
                    level.setBlock(chest, Blocks.CHEST.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, true), Block.UPDATE_CLIENTS);
                }
                // Du sable sur le couvercle, et il ne s'ouvrirait pas.
                if (level.getBlockState(mark.pos()).isSolidRender(level, mark.pos())) {
                    level.setBlock(mark.pos(), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                call.chests.add(chest);
            }
            rags(level, keel, size);
            return null;
        });
        Waterline.LOGGER.info("appel : épave posée en {}, coffres en {}", keel.toShortString(), call.chests.stream()
            .map(BlockPos::toShortString).toList());
        return true;
    }

    /** Les algues cacheraient tout. */
    private static void mow(ServerLevel level, BoundingBox around) {
        BlockPos.betweenClosedStream(around).filter(pos -> {
            BlockState state = level.getBlockState(pos);
            return state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT) || state.is(Blocks.SEAGRASS)
                || state.is(Blocks.TALL_SEAGRASS);
        }).forEach(pos -> level.setBlock(pos, Blocks.WATER.defaultBlockState(), QUIET));
    }

    /** Le grand mât, rallongé s'il est brisé, sa vergue, des lambeaux de voile et un fanal : ce qu'on voit de loin. */
    private static void rags(ServerLevel level, BlockPos keel, Vec3i size) {
        BlockPos stump = BlockPos.betweenClosedStream(keel, keel.offset(size).offset(-1, -1, -1))
            .filter(pos -> level.getBlockState(pos).is(BlockTags.LOGS)).map(BlockPos::immutable)
            .max(Comparator.comparingInt(BlockPos::getY)).orElse(null);
        if (stump == null) {
            return;
        }
        BlockState wood = level.getBlockState(stump).getBlock().defaultBlockState();
        for (int y = stump.getY(); y <= MASTHEAD; y++) {
            level.setBlock(stump.atY(y), wood, Block.UPDATE_CLIENTS);
        }
        BlockPos top = stump.atY(Math.max(stump.getY(), MASTHEAD));
        level.setBlock(top.above(), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (int side = -YARD; side <= YARD; side++) {
            BlockPos yard = top.offset(side, -1, 0);
            if (side != 0) {
                level.setBlock(yard, wood.setValue(BlockStateProperties.AXIS, Direction.Axis.X), Block.UPDATE_CLIENTS);
            }
            int length = 1 + level.getRandom().nextInt(5);
            for (int down = 1; side != 0 && down <= length; down++) {
                if (level.getBlockState(yard.below(down)).isAir()) {
                    level.setBlock(yard.below(down), Blocks.WHITE_WOOL.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Rend au fond ce qu'il était, une fois tout le monde parti. */
    static void clear(ServerLevel level, SeaLedger ledger) {
        for (Ruin ruin : ledger.ruins()) {
            if (ruin.due == 0 && ledger.call() == null) {
                ledger.cleared(ruin);
                ledger.ruin(new Ruin(ruin.corner, ruin.before, level.getGameTime() + SeaSettings.LINGER.get() * 1200L));
            }
            if (ruin.due == 0 || level.getGameTime() < ruin.due) {
                continue;
            }
            StructureTemplate before = new StructureTemplate();
            before.load(level.holderLookup(Registries.BLOCK), ruin.before);
            BoundingBox box = before.getBoundingBox(new StructurePlaceSettings(), ruin.corner);
            BlockPos middle = box.getCenter();
            boolean loaded = level.isLoaded(new BlockPos(box.minX(), box.minY(), box.minZ()))
                && level.isLoaded(new BlockPos(box.maxX(), box.minY(), box.maxZ()))
                && level.isLoaded(new BlockPos(box.minX(), box.minY(), box.maxZ()))
                && level.isLoaded(new BlockPos(box.maxX(), box.minY(), box.minZ()));
            if (!loaded || Calls.anyone(level, middle.getX(), middle.getZ(), UNSEEN)) {
                continue;
            }
            IsleJournal.unrecorded(() -> {
                BlockPos.betweenClosedStream(box).forEach(pos -> Clearable.tryClear(level.getBlockEntity(pos)));
                return before.placeInWorld(level, ruin.corner, ruin.corner,
                    new StructurePlaceSettings().setKeepLiquids(false), level.getRandom(), QUIET);
            });
            ledger.cleared(ruin);
            Waterline.LOGGER.info("appel : l'épave en {} a disparu", ruin.corner.toShortString());
        }
    }

    // ------------------------------------------------------------------ les coffres

    /** Vrai quand il ne reste rien à prendre. */
    static boolean emptied(ServerLevel level, SeaLedger ledger, Call call) {
        // Un boulet ou une explosion en a détruit un : il est perdu pour tout le monde.
        if (call.chests.removeIf(chest -> level.isLoaded(chest) && !level.getBlockState(chest).is(Blocks.CHEST))) {
            ledger.setDirty();
        }
        return call.chests.isEmpty();
    }

    private static Call sealed(ServerLevel level, BlockPos pos) {
        Call call = level.dimension() == Level.OVERWORLD ? SeaLedger.of(level.getServer()).call() : null;
        return call != null && call.chests.contains(pos) ? call : null;
    }

    /** Un coffre encore fermé ne se casse pas : il serait vide. */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && sealed(level, event.getPos()) != null) {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.literal("Ouvrez-le : son bois est trop dur."), true);
        }
    }

    /** Après tous les refus des autres gardes. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpen(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        Call call = sealed(level, event.getPos());
        if (call == null || !(level.getBlockEntity(event.getPos()) instanceof ChestBlockEntity chest)) {
            return;
        }
        String who = CrewLedger.of(player.server).roster().of(player.getUUID()).map(crew -> "equipage " + crew.id())
            .orElse(player.getStringUUID());
        long left = BUSY.getOrDefault(who, 0L) - level.getGameTime();
        if (left > 0) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            player.displayClientMessage(Component.literal("Le coffre suivant résiste encore "
                + (left + 19) / 20 + " s. Tenez la place !").withStyle(ChatFormatting.RED), true);
            return;
        }
        BUSY.put(who, level.getGameTime() + SeaSettings.CALL_REST.get() * 20L);
        open(player, call, event.getPos(), chest);
    }

    private static void open(ServerPlayer player, Call call, BlockPos pos, ChestBlockEntity chest) {
        ServerLevel level = player.serverLevel();
        Random dice = new Random(level.getRandom().nextLong());
        boolean last = call.chests.size() == 1;
        call.chests.remove(pos);
        SeaLedger.of(player.server).setDirty();
        // Le dernier est le meilleur : il vaut la peine de rester se battre pour lui.
        int coins = SeaSettings.CALL_DOUBLOONS.get();
        List<ItemStack> loot = new ArrayList<>(Treasure.coins(last ? coins - coins / 4 * 2 : coins / 4));
        Commodity[] all = Commodity.values();
        loot.add(Goods.cargo(all[dice.nextInt(all.length)], last ? 2 : 1));
        loot.addAll(Treasure.powder(dice));
        if (last) {
            loot.add(new ItemStack(Items.GOLD_INGOT, 2 + dice.nextInt(4)));
            Treasure.map(level, pos.getX(), pos.getZ()).ifPresent(loot::add);
        }
        Treasure.stow(chest, loot, dice);

        String name = player.getGameProfile().getName();
        int left = call.chests.size();
        if (left == 0) {
            String news = name + " a ouvert le dernier coffre de « " + call.name + " ».";
            Calls.tell(level, news, ChatFormatting.GOLD);
            Seasons.share(player, Deed.TRESOR);
        } else if (!call.found) {
            Calls.found(player, call, name + " a trouvé l'épave de « " + call.name + " » ! Encore " + left
                + (left > 1 ? " coffres fermés." : " coffre fermé."));
        } else {
            Calls.tell(level, name + " a ouvert un coffre de « " + call.name + " ». Encore " + left + ".",
                ChatFormatting.YELLOW);
        }
        Waterline.LOGGER.info("appel : {} ouvre le coffre en {}, reste {}", name, pos.toShortString(), left);
        guard(level, pos);
    }

    /** Des noyés de Minecraft, qui nagent : nos marins couleraient. */
    private static void guard(ServerLevel level, BlockPos around) {
        int risen = 0;
        for (int tries = 0; tries < 80 && risen < SeaSettings.CALL_GUARDS.get(); tries++) {
            BlockPos at = around.offset(level.getRandom().nextInt(13) - 6, level.getRandom().nextInt(5) - 1,
                level.getRandom().nextInt(13) - 6);
            Drowned drowned = level.getFluidState(at).is(FluidTags.WATER)
                && level.getFluidState(at.above()).is(FluidTags.WATER) && at.distManhattan(around) > 3
                ? EntityType.DROWNED.create(level) : null;
            if (drowned != null) {
                drowned.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
                if (level.noCollision(drowned)) {
                    level.addFreshEntity(drowned);
                    risen++;
                }
            }
        }
    }
}

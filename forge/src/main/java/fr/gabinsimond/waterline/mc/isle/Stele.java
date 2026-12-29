package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Conquest.Crown;
import fr.gabinsimond.waterline.core.port.Harbour;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.port.PortBoardBlock;
import fr.gabinsimond.waterline.mc.port.PortLedger;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La stèle des rois, à deux pas du tableau de chaque port : le dernier nom gravé dans la pierre, et
 * tous les autres d'un clic. Elle se dresse au premier couronnement.
 *
 * <p>Rien n'est retenu d'autre que les couronnes : la stèle se relit dans le monde, et se regrave
 * d'elle-même si on l'a démontée avec le port.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class Stele {

    /** Entre le tableau et le lampadaire du quai, d'un côté ou de l'autre. */
    private static final int[] PLACES = {-2, 2};
    private static final double SIGHT = 60;
    /** Ce que porte notre panneau, pour ne jamais prendre celui d'un joueur pour le nôtre. */
    private static final String MARK = "waterline_couronnes";
    /** Un panneau fait 90 points de large : au-delà d'environ quinze lettres, on passe à la ligne. */
    private static final int LETTERS = 15;

    private Stele() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 100 == 0) {
            for (Harbour harbour : Harbour.values()) {
                GlobalPos board = PortLedger.of(player.server).where(harbour).orElse(null);
                if (board != null && board.dimension().equals(player.level().dimension())
                        && board.pos().closerToCenterThan(player.position(), SIGHT)) {
                    engrave(player.serverLevel(), board.pos());
                }
            }
        }
    }

    /** Un port sans personne attend la première visite. */
    static void engrave(MinecraftServer server) {
        for (Harbour harbour : Harbour.values()) {
            PortLedger.of(server).where(harbour).ifPresent(board -> {
                ServerLevel level = server.getLevel(board.dimension());
                if (level != null) {
                    engrave(level, board.pos());
                }
            });
        }
    }

    private static void engrave(ServerLevel level, BlockPos board) {
        if (!level.isLoaded(board) || !level.getBlockState(board).is(PortRegistry.BOARD.get())) {
            return;
        }
        List<Crown> crowns = IsleLedger.of(level.getServer()).conquest().crowns();
        Direction sea = level.getBlockState(board).getValue(PortBoardBlock.FACING);
        for (int across : PLACES) {
            BlockPos foot = board.relative(sea.getClockWise(), across);
            Integer mark = mark(level, foot, sea);
            if (mark != null) {
                if (mark != crowns.hashCode()) {
                    IsleJournal.unrecorded(() -> crowns.isEmpty() ? raze(level, foot, sea)
                        : write(level, foot, sea, crowns));
                }
                return;
            }
        }
        if (crowns.isEmpty()) {
            return;
        }
        for (int across : PLACES) {
            BlockPos foot = board.relative(sea.getClockWise(), across);
            if (free(level, foot, sea)) {
                IsleJournal.unrecorded(() -> raise(level, foot, sea) && write(level, foot, sea, crowns));
                return;
            }
        }
    }

    private static BlockPos sign(BlockPos foot, Direction sea) {
        return foot.above().relative(sea);
    }

    /** L'empreinte des rois que la stèle connaît, ou {@code null} s'il n'y a pas de stèle ici. */
    private static Integer mark(ServerLevel level, BlockPos foot, Direction sea) {
        return level.getBlockEntity(sign(foot, sea)) instanceof SignBlockEntity sign
            && sign.getPersistentData().contains(MARK) ? sign.getPersistentData().getInt(MARK) : null;
    }

    private static boolean free(ServerLevel level, BlockPos foot, Direction sea) {
        for (int up = 0; up < 3; up++) {
            BlockState state = level.getBlockState(foot.above(up));
            boolean ours = state.is(stone(up).getBlock()); // le panneau seul a pu disparaître
            if (!state.isAir() && !ours) {
                return false;
            }
        }
        return level.getBlockState(sign(foot, sea)).isAir();
    }

    private static BlockState stone(int up) {
        return (up == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS
            : up == 1 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.GOLD_BLOCK).defaultBlockState();
    }

    private static boolean raise(ServerLevel level, BlockPos foot, Direction sea) {
        for (int up = 0; up < 3; up++) {
            level.setBlockAndUpdate(foot.above(up), stone(up));
        }
        return level.setBlockAndUpdate(sign(foot, sea),
            Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, sea));
    }

    private static boolean raze(ServerLevel level, BlockPos foot, Direction sea) {
        level.setBlock(sign(foot, sea), Blocks.AIR.defaultBlockState(),
            Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        for (int up = 0; up < 3; up++) {
            if (level.getBlockState(foot.above(up)).is(stone(up).getBlock())) {
                level.removeBlock(foot.above(up), false);
            }
        }
        return true;
    }

    private static boolean write(ServerLevel level, BlockPos foot, Direction sea, List<Crown> crowns) {
        if (!(level.getBlockEntity(sign(foot, sea)) instanceof SignBlockEntity sign)) {
            return false;
        }
        Crown last = crowns.get(crowns.size() - 1);
        String name = last.crew();
        int cut = name.length() <= LETTERS ? -1 : name.lastIndexOf(' ', LETTERS);
        if (cut <= 0) {
            cut = Math.min(LETTERS, name.length());
        }
        SignText text = new SignText().setColor(DyeColor.YELLOW).setHasGlowingText(true)
            .setMessage(0, Component.literal("Roi des mers").withStyle(style -> style.withClickEvent(
                new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/couronne palmares"))))
            .setMessage(1, Component.literal(name.substring(0, cut)))
            .setMessage(2, Component.literal(name.substring(cut).strip()))
            .setMessage(3, Component.literal("Saison " + last.season()));
        sign.setText(text, true);
        sign.setWaxed(true); // sans cire, un clic ouvrirait l'éditeur au lieu du palmarès
        sign.getPersistentData().putInt(MARK, crowns.hashCode());
        sign.setChanged();
        level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(),
            Block.UPDATE_CLIENTS);
        return true;
    }
}

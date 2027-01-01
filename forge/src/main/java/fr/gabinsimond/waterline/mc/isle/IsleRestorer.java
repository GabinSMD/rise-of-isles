package fr.gabinsimond.waterline.mc.isle;

import fr.gabinsimond.waterline.core.conquest.Isle;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.isle.IsleJournal.Note;
import fr.gabinsimond.waterline.mc.isle.IsleJournal.Window;
import fr.gabinsimond.waterline.mc.lookout.Lighthouses;
import fr.gabinsimond.waterline.mc.market.MarketStands;
import fr.gabinsimond.waterline.mc.port.PortRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Remet les blocs d'une île comme ils étaient, contenu des coffres compris.
 *
 * <p>Chaque remise en état passe elle-même par le journal : on peut donc la défaire. Ce que les
 * joueurs ont emporté reste dans leurs poches.
 */
final class IsleRestorer {

    /** Pose silencieuse : une torche revient avant son mur sans se décrocher. */
    private static final int QUIET =
        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private IsleRestorer() {}

    /** @return le nombre de blocs remis */
    static int restore(MinecraftServer server, IsleLedger ledger, Isle isle, Window window) {
        ServerLevel level = server.getLevel(ledger.mastOf(isle.id()).orElseThrow().dimension());
        if (level == null) {
            return 0;
        }
        List<Note> notes;
        try {
            notes = new ArrayList<>(IsleJournal.before(level, isle.id(), window));
        } catch (IOException e) {
            Waterline.LOGGER.error("journal de {} illisible, rien n'est remis", isle.id(), e);
            return 0;
        }
        notes.sort(Comparator.comparingInt(note -> note.pos().getY()));
        notes.removeIf(note -> MarketStands.holds(level, note.pos()) || Lighthouses.holds(level, note.pos())
            || lasting(note.state()) || lasting(level.getBlockState(note.pos()))
            || level.getBlockState(note.pos()) == note.state()
                && IsleJournal.contents(level, note.pos()).equals(note.data()));
        if (notes.isEmpty()) {
            return 0; // garde la fenêtre d'avant : on peut encore défaire la dernière remise
        }

        IsleJournal.mark();
        long start = System.currentTimeMillis();
        for (Note note : notes) {
            BlockPos pos = note.pos();
            // Noté tant qu'il est plein, puis vidé d'un coup : un coffre remplacé ne se répand pas.
            IsleJournal.beforeOpening(level, pos);
            level.removeBlockEntity(pos);
            level.setBlock(pos, note.state(), QUIET);
            BlockEntity holder = level.getBlockEntity(pos);
            if (holder != null) {
                holder.load(note.data());
                holder.setChanged();
            }
        }
        for (Note note : notes) {
            level.sendBlockUpdated(note.pos(), note.state(), note.state(), Block.UPDATE_CLIENTS);
            level.blockUpdated(note.pos(), note.state().getBlock());
            if (note.state().is(BlockTags.LOGS) || note.state().is(BlockTags.LEAVES)) {
                // Les feuilles restées en l'air doivent revoir leur tronc, sinon elles tomberaient.
                note.state().updateNeighbourShapes(level, note.pos(), Block.UPDATE_CLIENTS);
            }
        }
        long end = System.currentTimeMillis();
        ledger.restored(isle.id(), new Window(start, end));
        IsleJournal.mark();
        free(level, isle);
        Waterline.LOGGER.info("île {} : {} bloc(s) remis en {} ms", isle.id(), notes.size(), end - start);
        return notes.size();
    }

    /** Le mât suit la conquête et le tableau suit son port : jamais le journal. */
    private static boolean lasting(BlockState state) {
        return state.is(IsleRegistry.MAST.get()) || state.is(PortRegistry.BOARD.get());
    }

    /** Un mur est peut-être revenu là où quelqu'un se tenait. */
    private static void free(ServerLevel level, Isle isle) {
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && isle.watersHold(player.getX(), player.getZ())
                    && !level.noCollision(player)) {
                double y = player.getY();
                while (y < level.getMaxBuildHeight() && !level.noCollision(player,
                        player.getBoundingBox().move(0, y - player.getY(), 0))) {
                    y++;
                }
                player.teleportTo(player.getX(), y, player.getZ());
            }
        }
    }
}

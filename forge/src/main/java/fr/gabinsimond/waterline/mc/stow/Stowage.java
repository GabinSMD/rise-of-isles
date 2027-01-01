package fr.gabinsimond.waterline.mc.stow;

import fr.gabinsimond.waterline.core.crew.Role;
import fr.gabinsimond.waterline.core.stow.HullClass;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.crew.CrewLedger;
import fr.gabinsimond.waterline.mc.gunnery.Shipwrecks;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Qui pose, ouvre et retire les coffres de bord.
 *
 * <p>La taille du navire dit combien de coffres il porte. Le rôle dans l'équipage dit qui pose les coffres communs, et
 * combien de place on a dans le sien. Le rang de saison n'y change rien : il ne donne aucun avantage.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
final class Stowage {

    /**
     * @param stranger vrai quand le refus vient de ce que le navire est à un autre équipage
     * @param words    à montrer au joueur, refus ou non
     */
    record Verdict(boolean allowed, boolean stranger, String words) {

        static Verdict yes(String words) {
            return new Verdict(true, false, words);
        }

        static Verdict no(String words) {
            return new Verdict(false, false, words);
        }
    }

    private Stowage() {}

    private static Role role(ServerPlayer player) {
        return CrewLedger.of(player.server).roster().roleOf(player.getUUID());
    }

    /** Vrai si ce navire est à un autre équipage. Une épave n'est plus à personne. */
    private static boolean foreign(ServerPlayer player, LoadedServerShip ship) {
        return !CrewLedger.of(player.server).mayUse(ship.getId(), player.getUUID());
    }

    // ------------------------------------------------------------------ poser

    static Verdict placing(ServerPlayer player, BlockPos pos, boolean shared) {
        ServerLevel level = player.serverLevel();
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return Verdict.no("Ce coffre se pose à bord d'un navire.");
        }
        if (CrewLedger.of(player.server).isWreck(ship.getId())) {
            return Verdict.no("On n'aménage pas une épave.");
        }
        if (foreign(player, ship)) {
            return Verdict.no("Ce navire n'est pas le vôtre.");
        }
        if (shared && !role(player).atLeast(StowSettings.PLACING.get())) {
            return Verdict.no("Seuls le capitaine et ses quartiers-maîtres posent un coffre d'équipage.");
        }
        Inventory aboard = Inventory.of(level, ship);
        if (!shared && aboard.chests.stream().anyMatch(one -> one instanceof Locker locker && locker.belongs(player))) {
            return Verdict.no("Vous avez déjà votre coffre à bord.");
        }
        HullClass size = HullClass.of(aboard.blocks);
        long there = aboard.chests.stream().filter(one -> one instanceof CrewChest == shared).count();
        int most = StowSettings.most(size, shared);
        if (there >= most) {
            return Verdict.no("Plus de place : " + size.title() + " porte " + most + (shared ? " coffre" + (most > 1 ? "s" : "")
                + " d'équipage." : " coffre" + (most > 1 ? "s" : "") + " de marin."));
        }
        return Verdict.yes(shared ? "Coffre d'équipage " + (there + 1) + " sur " + most + "."
            : "Votre coffre : " + 9 * StowSettings.rows(role(player)) + " places de " + role(player).title() + ".");
    }

    /** Ce qu'un navire porte : ses blocs, et ses coffres de bord. */
    private record Inventory(int blocks, List<StowEntity> chests) {

        static Inventory of(ServerLevel level, LoadedServerShip ship) {
            List<StowEntity> chests = new ArrayList<>();
            int[] blocks = {0};
            ship.getActiveChunksSet().forEach((x, z) -> {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    return;
                }
                for (BlockEntity holder : chunk.getBlockEntities().values()) {
                    if (holder instanceof StowEntity stow) {
                        chests.add(stow);
                    }
                }
                for (LevelChunkSection section : chunk.getSections()) {
                    if (!section.hasOnlyAir()) {
                        section.getStates().count((state, count) -> blocks[0] += built(state) ? count : 0);
                    }
                }
            });
            return new Inventory(blocks[0], chests);
        }

        /** L'eau de cale est faite de blocs elle aussi : un navire qui coule ne grandit pas. */
        private static boolean built(BlockState state) {
            return !state.isAir() && !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock);
        }
    }

    // ------------------------------------------------------------------ ouvrir

    /** Un coffre d'équipage. À terre, une fois le navire démonté, il s'ouvre comme un coffre ordinaire. */
    static Verdict opening(ServerPlayer player, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(player.serverLevel(), pos);
        if (ship == null || CrewLedger.of(player.server).masterOf(ship.getId()).isEmpty()) {
            return Verdict.yes("");
        }
        if (foreign(player, ship)) {
            return new Verdict(false, true, "");
        }
        return role(player).atLeast(StowSettings.OPENING.get()) ? Verdict.yes("")
            : Verdict.no("Votre capitaine garde la clé.");
    }

    /** Son propre coffre : seulement à bord d'un navire à soi, sinon il mènerait partout. */
    static Verdict reaching(ServerPlayer player, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(player.serverLevel(), pos);
        if (ship == null) {
            return Verdict.no("Votre coffre ne s'ouvre qu'à bord.");
        }
        if (CrewLedger.of(player.server).isWreck(ship.getId()) || foreign(player, ship)) {
            return Verdict.no("Ce navire est perdu, pas vos affaires : posez un coffre sur le prochain.");
        }
        return Verdict.yes("");
    }

    /** Sous le feu, on reprend ses affaires mais on n'en met pas à l'abri. */
    static boolean underFire(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        return ship != null && Shipwrecks.underFire(ship.getId(), level.getGameTime());
    }

    /** Prévient tout l'équipage de ce navire, où qu'il soit. */
    static void alarm(ServerLevel level, BlockPos pos, String words) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        CrewLedger crews = CrewLedger.of(level.getServer());
        UUID master = ship == null ? null : crews.masterOf(ship.getId()).orElse(null);
        if (master != null) {
            level.getServer().getPlayerList().getPlayers().stream()
                .filter(one -> crews.roster().together(master, one.getUUID()))
                .forEach(one -> one.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.RED)));
        }
    }

    // ------------------------------------------------------------------ retirer

    /** Sans cela, une hache ouvrirait plus vite que le crochet, et un matelot viderait le navire de ses coffres. */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getState().getBlock() instanceof StowBlock) || !(event.getPlayer() instanceof ServerPlayer player)
                || player.hasPermissions(2)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, event.getPos());
        if (ship == null || CrewLedger.of(player.server).masterOf(ship.getId()).isEmpty()) {
            return;
        }
        BlockEntity holder = level.getBlockEntity(event.getPos());
        String refusal = null;
        if (holder instanceof CrewChest chest) {
            refusal = chest.gaping() ? null : foreign(player, ship) ? "Cloué au pont. Forcez la serrure : clic droit."
                : role(player).atLeast(StowSettings.PLACING.get()) ? null : "Seuls le capitaine et ses quartiers-maîtres le retirent.";
        } else if (holder instanceof Locker locker && !locker.belongs(player)
                && (foreign(player, ship) || !role(player).atLeast(StowSettings.PLACING.get()))) {
            refusal = "Ce coffre n'est pas le vôtre.";
        }
        if (refusal != null) {
            player.displayClientMessage(Component.literal(refusal), true);
            event.setCanceled(true);
        }
    }
}

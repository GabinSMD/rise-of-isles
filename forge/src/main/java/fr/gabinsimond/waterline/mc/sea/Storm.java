package fr.gabinsimond.waterline.mc.sea;

import fr.gabinsimond.waterline.core.trade.Commodity;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.block.SailBlock;
import fr.gabinsimond.waterline.mc.block.WaterlineBlocks;
import fr.gabinsimond.waterline.mc.port.Goods;
import fr.gabinsimond.waterline.mc.port.HavenGuard;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * La tempête : un pari. Toile hissée, on file, mais elle se déchire ; toile affalée, on l'attend. Elle passe sur
 * toute la mer à la fois, comme la pluie de Minecraft.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Storm {

    /** L'instant où elle éclate, puis celui où elle finit. Zéro par beau temps. */
    private static long breaks;
    private static long ends;
    private static boolean raging;

    private Storm() {}

    public static boolean brewing() {
        return ends != 0;
    }

    /** De 0, beau temps, à 1. Le vent se lève pendant le préavis : on la sent venir. */
    static double strength(ServerLevel level) {
        double left = (breaks - level.getGameTime()) / (SeaSettings.STORM_NOTICE.get() * 20.0 + 1);
        return brewing() ? Math.max(0, Math.min(1, 1 - left)) : 0;
    }

    static boolean gather(ServerLevel level) {
        if (brewing()) {
            return false;
        }
        int notice = SeaSettings.STORM_NOTICE.get();
        breaks = level.getGameTime() + notice * 20L;
        ends = breaks + SeaSettings.STORM_MINUTES.get() * 1200L;
        level.setWeatherParameters(0, (int) (ends - level.getGameTime()), true, false);
        tell(level, "Le ciel se charge. La tempête sera là dans " + notice
            + " secondes : affalez les voiles, ou courez devant.", ChatFormatting.YELLOW);
        return true;
    }

    /** Fait revenir le beau temps tout de suite. */
    static void calm(ServerLevel level) {
        breaks = 0;
        ends = 0;
        raging = false;
        RigAttachment.swell(0);
        level.setWeatherParameters(12_000, 0, false, false);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || !brewing() || level.getGameTime() % 20 != 0) {
            return;
        }
        long now = level.getGameTime();
        if (now >= ends) {
            calm(level);
            tell(level, "La tempête est passée.", ChatFormatting.AQUA);
            flotsam(level);
            return;
        }
        if (now < breaks) {
            return;
        }
        if (!raging) {
            raging = true;
            level.setWeatherParameters(0, (int) (ends - now), true, true);
            tell(level, "La tempête est sur nous !", ChatFormatting.RED);
        }
        RigAttachment.swell(SeaSettings.STORM_SWELL.get() / 100.0);
        int every = SeaSettings.STORM_TEAR.get();
        if (every > 0 && now / 20 % every == 0) {
            Set<Long> torn = new HashSet<>();
            for (ServerPlayer player : level.players()) {
                Voyages.under(player).filter(ship -> torn.add(ship.getId()) && !HavenGuard.docked(level, ship))
                    .ifPresent(ship -> tear(level, ship));
            }
        }
    }

    /** Le dernier cran tient toujours : une tempête abîme, elle ne laisse personne au milieu de l'eau. */
    private static void tear(ServerLevel level, LoadedServerShip ship) {
        AABBic box = ship.getShipAABB();
        if (box == null) {
            return;
        }
        List<BlockPos> cloth = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                box.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (state.is(WaterlineBlocks.SAIL.get()) && state.getValue(SailBlock.HOISTED)
                    && state.getValue(SailBlock.INTEGRITY) > 1) {
                cloth.add(pos.immutable());
            }
        }
        if (cloth.isEmpty()) {
            return;
        }
        BlockPos pos = cloth.get(level.getRandom().nextInt(cloth.size()));
        BlockState state = level.getBlockState(pos);
        level.setBlock(pos, state.setValue(SailBlock.INTEGRITY, state.getValue(SailBlock.INTEGRITY) - 1),
            Block.UPDATE_ALL);
        for (ServerPlayer player : level.players()) {
            if (Voyages.under(player).filter(one -> one.getId() == ship.getId()).isPresent()) {
                player.playNotifySound(SoundEvents.WOOL_BREAK, SoundSource.WEATHER, 1.5f, 0.6f);
                player.displayClientMessage(Component.literal("Une voile se déchire. Affalez-la, ou recousez-la "
                    + "avec de la laine."), true);
            }
        }
    }

    /** Ce que d'autres ont perdu, près de chaque navire resté en mer. */
    private static void flotsam(ServerLevel level) {
        int crates = SeaSettings.STORM_CRATES.get();
        Set<Long> served = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            LoadedServerShip ship = Voyages.under(player).orElse(null);
            if (crates == 0 || ship == null || !served.add(ship.getId()) || HavenGuard.docked(level, ship)) {
                continue;
            }
            for (int angle = 0; angle < 360; angle += 30) {
                double toward = Voyages.course(player) + Math.toRadians(angle);
                double[] at = {player.getX() + 60 * Math.sin(toward), player.getZ() - 60 * Math.cos(toward)};
                BlockPos sea = BlockPos.containing(at[0], level.getSeaLevel() - 1, at[1]);
                if (level.isLoaded(sea) && !level.getFluidState(sea).isEmpty()) {
                    Commodity[] all = Commodity.values();
                    for (int i = 0; i < crates; i++) {
                        Voyages.adrift(level, at[0], at[1], 8,
                            Goods.cargo(all[level.getRandom().nextInt(all.length)], 1));
                    }
                    player.sendSystemMessage(Component.literal("Des caisses dérivent "
                        + Voyages.where(player, at) + ".").withStyle(ChatFormatting.GOLD));
                    break;
                }
            }
        }
    }

    private static void tell(ServerLevel level, String news, ChatFormatting colour) {
        level.players().forEach(player ->
            player.sendSystemMessage(Component.literal(news).withStyle(colour)));
    }

    static String describe(ServerLevel level) {
        long left = Math.max(0, (raging ? ends : breaks) - level.getGameTime()) / 20;
        return raging ? "Tempête : encore " + left + " secondes." : "Tempête dans " + left + " secondes.";
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        breaks = 0;
        ends = 0;
        raging = false;
        RigAttachment.swell(0);
    }
}

package fr.gabinsimond.waterline.mc.sea;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.gabinsimond.waterline.core.Bow;
import fr.gabinsimond.waterline.core.sea.Wind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.WaterlineNetwork;
import fr.gabinsimond.waterline.mc.net.WindView;
import fr.gabinsimond.waterline.mc.rig.RigAttachment;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/** Le vent du serveur : il pousse les navires, et chaque joueur en est prévenu une fois par seconde. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Winds {

    private static volatile Wind now = Wind.STEADY;

    /** Imposé par une commande, ou {@code null}. */
    private static Wind held;

    private Winds() {}

    @SubscribeEvent
    public static void onTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) {
            return;
        }
        double storm = Storm.strength(level);
        now = blow(level, storm);
        double push = SeaSettings.STORM_WIND.get() / 100.0;
        RigAttachment.wind(now, SeaSettings.WIND_BONUS.get() / 100.0, 1 + storm * (push - 1));
        for (ServerPlayer player : level.players()) {
            LoadedServerShip ship = Voyages.under(player).orElse(null);
            Bow bow = ship == null ? Bow.NORTH
                : ship.getOrPutAttachment(RigAttachment.class, RigAttachment::new).rig().bow();
            WaterlineNetwork.show(player, new WindView((float) now.toward(), (float) now.force(), (float) storm,
                SeaSettings.WIND_BONUS.get() > 0, ship == null ? WindView.ASHORE : ship.getId(), bow));
        }
    }

    private static Wind blow(ServerLevel level, double storm) {
        Wind fair = held;
        if (fair == null) {
            double minutes = level.getGameTime() / 1200.0 * SeaSettings.WIND_CHANGE.get() / 100;
            fair = Wind.fair(level.getSeed(), minutes);
        }
        return fair.storm(storm, SeaSettings.STORM_WIND.get() / 100.0, level.getGameTime() / 20.0);
    }

    /** « Bonne brise, du nord-ouest. » */
    static String describe() {
        return now.title() + ", " + now.from() + ".";
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        held = null;
        now = Wind.STEADY;
        RigAttachment.wind(Wind.STEADY, 0, 1);
    }

    // ------------------------------------------------------------------ commandes

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("naval").then(Commands.literal("vent")
            .requires(source -> source.hasPermission(2))
            .executes(context -> say(context.getSource()))
            .then(Commands.literal("libre").executes(context -> hold(context.getSource(), null)))
            .then(Commands.argument("vientDe", IntegerArgumentType.integer(0, 360))
                .executes(context -> hold(context.getSource(), from(IntegerArgumentType.getInteger(context, "vientDe"), 1)))
                .then(Commands.argument("force", DoubleArgumentType.doubleArg(0, 3))
                    .executes(context -> hold(context.getSource(), from(IntegerArgumentType.getInteger(context, "vientDe"),
                        DoubleArgumentType.getDouble(context, "force"))))))));
    }

    private static Wind from(int degrees, double force) {
        return new Wind(Math.toRadians(degrees - 180), force);
    }

    private static int hold(CommandSourceStack source, Wind wind) {
        held = wind;
        source.sendSuccess(() -> Component.literal(wind == null ? "vent libre"
            : "vent tenu : " + wind.title() + ", " + wind.from()), true);
        return 1;
    }

    private static int say(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "%s Vient de %03d°, force %.2f%s", describe(),
            Math.floorMod(Math.round((float) Math.toDegrees(now.toward())) + 180, 360), now.force(),
            held == null ? "" : ", tenu")), false);
        return 1;
    }
}

package fr.gabinsimond.waterline.mc.client.season;

import fr.gabinsimond.waterline.core.sea.Pilot;
import fr.gabinsimond.waterline.core.sea.Wind;
import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.net.WindView;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;

/** Le vent tel que ce joueur le voit : celui du serveur, reçu une fois par seconde et adouci entre deux. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID, value = Dist.CLIENT)
public final class Breeze {

    /** Une bonne brise, en blocs par seconde : un navire lancé l'emporte. */
    private static final double SPEED = 2.5;

    /** En dessous de cette erre, on ne sait pas où est l'étrave. */
    private static final double UNDERWAY = 0.4;

    /** De quoi rattraper la dernière nouvelle en une seconde environ. */
    private static final double EASE = 0.08;

    private static WindView told;
    private static Wind now = Wind.STEADY;
    private static float storm;

    private Breeze() {}

    public static void receive(WindView view) {
        if (told == null) {
            now = new Wind(view.toward(), view.force());
            storm = view.storm();
        }
        told = view;
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        told = null;
        now = Wind.STEADY;
        storm = 0;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && told != null && !Minecraft.getInstance().isPaused()) {
            now = new Wind(Pilot.wrap(now.toward() + EASE * Pilot.wrap(told.toward() - now.toward())),
                now.force() + EASE * (told.force() - now.force()));
            storm += (float) EASE * (told.storm() - storm);
        }
    }

    /** Les dernières nouvelles du serveur, ou {@code null} avant les premières. */
    @Nullable
    public static WindView told() {
        return told;
    }

    public static Wind now() {
        return now;
    }

    /** De 0, beau temps, à 1. */
    public static float storm() {
        return storm;
    }

    /** Où il porte un pavillon, vu du navire où il est, ou du sol. */
    static Vector3d apparent(Ship ship, float time) {
        double angle = now.toward() + 0.06 * Math.sin(time * 0.021);
        Vector3d way = new Vector3d(Math.sin(angle), 0, -Math.cos(angle)).mul(SPEED * now.force());
        if (ship != null) {
            way.sub(ship.getVelocity());
            ship.getTransform().getShipToWorldRotation().transformInverse(way);
        }
        return way;
    }

    /** Ce qu'une étoffe pend : 1 par bonne brise, presque rien dans un coup de vent. */
    static float slack() {
        return Mth.clamp(2.1f - 1.1f * (float) now.force(), 0.25f, 1.6f);
    }

    /** Où il gonfle une voile : vers l'avant d'un navire qui marche, d'où qu'il vente, car elles s'orientent seules. */
    public static Vector3d felt(Ship ship, float time) {
        if (ship == null || ship.getVelocity().length() < UNDERWAY) {
            return apparent(ship, time);
        }
        Vector3d way = new Vector3d(ship.getVelocity()).normalize().mul(2 * SPEED * Mth.clamp(now.force(), 0.5, 1.4));
        return ship.getTransform().getShipToWorldRotation().transformInverse(way);
    }
}

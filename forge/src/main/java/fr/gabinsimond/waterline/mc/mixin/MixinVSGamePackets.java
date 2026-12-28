package fr.gabinsimond.waterline.mc.mixin;

import kotlin.Unit;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.mod.common.networking.PacketEntityShipMotion;
import org.valkyrienskies.mod.common.networking.PacketMobShipRotation;
import org.valkyrienskies.mod.common.networking.VSGamePackets;

/**
 * Ramène au fil du jeu deux paquets que Valkyrien Skies 2.4.11 traite sur le fil du réseau.
 *
 * <p>Ils déplacent une entité portée par un navire. Faits ailleurs que sur le fil du jeu, ils changent
 * les listes d'entités pendant que le jeu les parcourt, et il plante sur une
 * {@code ConcurrentModificationException}. Plus il y a de monde sur un quai, plus c'est fréquent.
 *
 * <p>Sans effet, plutôt qu'en échec, si une autre version de Valkyrien Skies a changé ces méthodes.
 */
@Mixin(value = VSGamePackets.class, remap = false)
public abstract class MixinVSGamePackets {

    @Shadow
    private static Unit registerHandlers$lambda$11$lambda$6(PacketEntityShipMotion motion) {
        throw new AssertionError();
    }

    @Shadow
    private static Unit registerHandlers$lambda$11$lambda$7(PacketMobShipRotation rotation) {
        throw new AssertionError();
    }

    @Inject(method = "registerHandlers$lambda$11$lambda$6", at = @At("HEAD"), cancellable = true, require = 0)
    private static void waterline$moveOnGameThread(PacketEntityShipMotion motion,
                                                   CallbackInfoReturnable<Unit> cir) {
        waterline$onGameThread(() -> registerHandlers$lambda$11$lambda$6(motion), cir);
    }

    @Inject(method = "registerHandlers$lambda$11$lambda$7", at = @At("HEAD"), cancellable = true, require = 0)
    private static void waterline$turnOnGameThread(PacketMobShipRotation rotation,
                                                   CallbackInfoReturnable<Unit> cir) {
        waterline$onGameThread(() -> registerHandlers$lambda$11$lambda$7(rotation), cir);
    }

    private static void waterline$onGameThread(Runnable handler, CallbackInfoReturnable<Unit> cir) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(handler);
            cir.setReturnValue(Unit.INSTANCE);
        }
    }
}

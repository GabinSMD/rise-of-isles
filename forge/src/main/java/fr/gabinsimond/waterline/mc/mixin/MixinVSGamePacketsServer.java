package fr.gabinsimond.waterline.mc.mixin;

import kotlin.Unit;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.core.internal.world.VsiPlayer;
import org.valkyrienskies.mod.common.networking.PacketEntityShipMotion;
import org.valkyrienskies.mod.common.networking.PacketPlayerShipMotion;
import org.valkyrienskies.mod.common.networking.VSGamePackets;
import org.valkyrienskies.mod.common.util.MinecraftPlayer;

/**
 * Le même remède que {@link MixinVSGamePackets}, du côté du serveur : un joueur porté par un navire, ou
 * l'entité qu'il conduit, y était déplacé depuis le fil du réseau. Là, c'est le serveur entier qui
 * pouvait tomber.
 */
@Mixin(value = VSGamePackets.class, remap = false)
public abstract class MixinVSGamePacketsServer {

    @Shadow
    private static Unit registerHandlers$lambda$11$lambda$8(PacketPlayerShipMotion motion, VsiPlayer player) {
        throw new AssertionError();
    }

    @Shadow
    private static Unit registerHandlers$lambda$11$lambda$9(PacketEntityShipMotion motion, VsiPlayer player) {
        throw new AssertionError();
    }

    @Inject(method = "registerHandlers$lambda$11$lambda$8", at = @At("HEAD"), cancellable = true, require = 0)
    private static void waterline$playerOnServerThread(PacketPlayerShipMotion motion, VsiPlayer player,
                                                       CallbackInfoReturnable<Unit> cir) {
        waterline$onServerThread(player, () -> registerHandlers$lambda$11$lambda$8(motion, player), cir);
    }

    @Inject(method = "registerHandlers$lambda$11$lambda$9", at = @At("HEAD"), cancellable = true, require = 0)
    private static void waterline$mountOnServerThread(PacketEntityShipMotion motion, VsiPlayer player,
                                                      CallbackInfoReturnable<Unit> cir) {
        waterline$onServerThread(player, () -> registerHandlers$lambda$11$lambda$9(motion, player), cir);
    }

    private static void waterline$onServerThread(VsiPlayer player, Runnable handler,
                                                 CallbackInfoReturnable<Unit> cir) {
        MinecraftServer server = player instanceof MinecraftPlayer wrapped
            ? wrapped.getPlayer().getServer() : null;
        if (server != null && !server.isSameThread()) {
            server.execute(handler);
            cir.setReturnValue(Unit.INSTANCE);
        }
    }
}

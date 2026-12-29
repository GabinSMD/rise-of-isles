package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.dress.Dress;
import fr.gabinsimond.waterline.mc.client.dress.Muster;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La liste des joueurs (Tab) sur une de nos cartes. */
@Mixin(PlayerTabOverlay.class)
abstract class MixinPlayerTabOverlay {

    @Shadow private Component header;
    @Shadow private Component footer;

    @Shadow
    private List<PlayerInfo> getPlayerInfos() {
        throw new AssertionError();
    }

    @Shadow
    public abstract Component getNameForDisplay(PlayerInfo info);

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void waterline$muster(GuiGraphics graphics, int width, Scoreboard board, Objective objective,
                                  CallbackInfo info) {
        if (Dress.worn()) {
            List<Muster.Sailor> sailors = getPlayerInfos().stream()
                .map(sailor -> new Muster.Sailor(sailor, getNameForDisplay(sailor))).toList();
            if (!sailors.isEmpty()) {
                Muster.draw(graphics, width, sailors, header, footer, board, objective);
            }
            info.cancel();
        }
    }
}

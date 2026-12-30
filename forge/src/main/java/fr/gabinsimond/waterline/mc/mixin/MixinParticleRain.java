package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.season.Breeze;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Particle Rain, dans notre pack, dessine la pluie et a son propre vent, toujours vers le nord-ouest. Le nôtre prend sa
 * place : la pluie penche du côté où il souffle. Sans ce mod, rien ne se passe.
 */
@Pseudo
@Mixin(targets = "pigcart.particlerain.ParticleRain", remap = false)
public abstract class MixinParticleRain {

    @Inject(method = "getWind(DDD)Lorg/joml/Vector3f;", at = @At("RETURN"), cancellable = true, require = 0)
    private static void waterline$sameWind(double x, double y, double z, CallbackInfoReturnable<Vector3f> cir) {
        // Le sien varie d'un point à l'autre : on en garde les bouffées et le réglage du joueur, on change le sens.
        float theirs = cir.getReturnValue().length();
        if (Breeze.told() != null && theirs > 0) {
            float strength = 0.7f * theirs + 0.3f * theirs * (float) Breeze.now().force();
            cir.setReturnValue(new Vector3f((float) Breeze.now().east(), 0, (float) Breeze.now().south()).mul(strength));
        }
    }
}

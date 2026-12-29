package fr.gabinsimond.waterline.mc.mixin;

import fr.gabinsimond.waterline.mc.client.BarqueClient;
import fr.gabinsimond.waterline.mc.mooring.Barque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dans la barque, les deux premiers tiennent vraiment leurs rames. */
@Mixin(HumanoidModel.class)
abstract class MixinHumanoidModel {

    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightArm;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void waterline$row(LivingEntity who, float swing, float amount, float age, float yaw, float pitch,
                               CallbackInfo info) {
        if (!(who.getVehicle() instanceof Barque barque)) {
            return;
        }
        int rower = barque.getPassengers().indexOf(who);
        if (rower < 0 || rower > 1) {
            return;
        }
        float partial = Minecraft.getInstance().getFrameTime();
        waterline$hold(leftArm, BarqueClient.stroke(barque, 0, rower, partial), 1);
        waterline$hold(rightArm, BarqueClient.stroke(barque, 1, rower, partial), -1);
    }

    /** Les bras suivent le manche, qui va à l'opposé de la pelle. */
    private static void waterline$hold(ModelPart arm, float[] stroke, int side) {
        arm.xRot = -1.15f - stroke[0] * 0.35f + stroke[1] * 0.12f;
        arm.yRot = side * -0.12f;
        arm.zRot = 0;
    }
}

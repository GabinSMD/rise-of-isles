package fr.gabinsimond.waterline.mc.nature;

import java.util.List;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** Un plat en bol qui remet sur pied, ou une boisson en bouteille. Le récipient se rend. */
final class SailorsMeal extends Item {

    /** Le scorbut du gabier : la cochléaire en vient à bout, et du chant d'une sirène en colère aussi. */
    private static final List<MobEffect> AILMENTS =
        List.of(MobEffects.POISON, MobEffects.HUNGER, MobEffects.WEAKNESS, MobEffects.CONFUSION);

    private final boolean remedy;

    SailorsMeal(Properties properties, boolean remedy) {
        super(properties);
        this.remedy = remedy;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
        if (remedy && !level.isClientSide) {
            AILMENTS.forEach(eater::removeEffect);
        }
        ItemStack left = super.finishUsingItem(stack, level, eater);
        if (eater instanceof Player player && player.getAbilities().instabuild) {
            return left;
        }
        ItemStack empty = new ItemStack(remedy ? Items.BOWL : Items.GLASS_BOTTLE);
        if (left.isEmpty()) {
            return empty;
        }
        if (eater instanceof Player player && !level.isClientSide && !player.getInventory().add(empty)) {
            player.drop(empty, false);
        }
        return left;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return remedy ? UseAnim.EAT : UseAnim.DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return remedy ? super.getEatingSound() : SoundEvents.GENERIC_DRINK;
    }
}

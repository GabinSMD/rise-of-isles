package fr.gabinsimond.waterline.mc.town;

import fr.gabinsimond.waterline.mc.Waterline;
import fr.gabinsimond.waterline.mc.folk.Townsman;
import fr.gabinsimond.waterline.mc.mooring.Ferryman;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Dans un monde d'avant, nos gens étaient des villageois : ils changent d'habits dès qu'ils sont en vue. */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class Wardrobe {

    private Wardrobe() {}

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Villager old) || old instanceof Townsman || old.level().isClientSide
                || old.tickCount % 10 != 1 || old.isRemoved()) {
            return;
        }
        Townsfolk.attire(old).or(() -> Islanders.attire(old)).or(() -> Ferryman.attire(old))
            .ifPresent(attire -> Townsman.replace(old, attire));
    }
}

package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.core.season.Career.Worn;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.mc.Waterline;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les pavillons gagnés, en objet. Aucune recette n'en donne : on ne l'a qu'en le gagnant, ou en le volant.
 */
@Mod.EventBusSubscriber(modid = Waterline.MOD_ID)
public final class SeasonFlags {

    static final String SEASON = "season";
    static final String PIECE = "piece";

    private SeasonFlags() {}

    static ItemStack stack(int season, Reward reward, String owner) {
        ItemStack flag = new ItemStack(SeasonRegistry.FLAG_ITEM.get());
        CompoundTag tag = new CompoundTag();
        tag.putInt(SEASON, season);
        tag.putString(PIECE, reward.id());
        BlockItem.setBlockEntityData(flag, SeasonRegistry.FLAG_ENTITY.get(), tag);
        // Le nom suit le pavillon hissé puis repris : chacun lit à qui il fut.
        flag.setHoverName(Component.literal(reward.title() + ", saison " + season + " · " + owner)
            .withStyle(style -> style.withItalic(false).withColor(
                reward == Reward.PAVILLON_ROI || reward == Reward.PAVILLON_LEGENDE
                    ? ChatFormatting.GOLD : ChatFormatting.WHITE)));
        return flag;
    }

    /** Quel pavillon c'est. Sans rien d'écrit, celui de la première saison. */
    static Worn read(CompoundTag tag) {
        Optional<Reward> piece = tag == null ? Optional.empty() : Reward.byId(tag.getString(PIECE));
        return new Worn(tag == null ? 1 : Math.max(1, tag.getInt(SEASON)),
            piece.filter(one -> one.kind() == Reward.Kind.FLAG).orElse(Reward.PAVILLON));
    }

    public static Worn read(ItemStack stack) {
        return read(BlockItem.getBlockEntityData(stack));
    }

    /** On peut voler un pavillon, pas effacer le nom de qui l'a gagné. */
    @SubscribeEvent
    public static void onAnvil(AnvilUpdateEvent event) {
        if (event.getLeft().is(SeasonRegistry.FLAG_ITEM.get())) {
            event.setCanceled(true);
        }
    }
}

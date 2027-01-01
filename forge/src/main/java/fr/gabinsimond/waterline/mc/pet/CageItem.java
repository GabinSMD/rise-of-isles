package fr.gabinsimond.waterline.mc.pet;

import fr.gabinsimond.waterline.core.pet.Species;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Une cage et son familier : un vrai objet, qui s'échange, se vend et se perd. L'ouvrir, c'est adopter la bête. */
public final class CageItem extends Item {

    private static final String NAME = "Nom";
    private static final String COAT = "Robe";

    private final Species species;

    CageItem(Species species, Properties properties) {
        super(properties);
        this.species = species;
    }

    /** La cage de ce familier, avec son nom et sa robe. */
    static ItemStack of(Species species, PetLedger.Kept kept) {
        ItemStack cage = new ItemStack(PetRegistry.cage(species));
        cage.getOrCreateTag().putString(NAME, kept.name);
        cage.getOrCreateTag().putInt(COAT, kept.coat);
        return cage;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack cage = player.getItemInHand(hand);
        if (player instanceof ServerPlayer one) {
            CompoundTag tag = cage.getTag();
            String name = tag != null && !tag.getString(NAME).isEmpty() ? tag.getString(NAME)
                : species.name(level.random.nextInt(100));
            int coat = tag != null && tag.contains(COAT) ? tag.getInt(COAT) : level.random.nextInt(Species.COATS);
            if (!Pets.adopt(one, species, new PetLedger.Kept(name, coat))) {
                return InteractionResultHolder.fail(cage);
            }
            return InteractionResultHolder.success(
                ItemUtils.createFilledResult(cage, player, new ItemStack(PetRegistry.EMPTY_CAGE.get())));
        }
        return InteractionResultHolder.success(cage);
    }

    @Override
    public void appendHoverText(ItemStack cage, Level level, List<Component> lines, TooltipFlag flag) {
        if (cage.getTag() != null && !cage.getTag().getString(NAME).isEmpty()) {
            lines.add(Component.literal(cage.getTag().getString(NAME)).withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.literal("Clic droit : l'adopter").withStyle(ChatFormatting.GRAY));
    }
}

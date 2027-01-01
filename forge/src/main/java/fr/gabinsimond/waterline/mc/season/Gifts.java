package fr.gabinsimond.waterline.mc.season;

import fr.gabinsimond.waterline.core.pet.Species;
import fr.gabinsimond.waterline.core.season.Reward;
import fr.gabinsimond.waterline.core.trinket.Trinket;
import fr.gabinsimond.waterline.mc.pet.PetRegistry;
import fr.gabinsimond.waterline.mc.trinket.TrinketRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Les récompenses de rang qui sont des objets : remises une fois par saison, puis à chacun d'y veiller. */
public final class Gifts {

    private Gifts() {}

    /** L'objet lui-même. Une nouvelle pièce {@link Reward.Kind#ITEM} n'a besoin que d'une ligne ici. */
    private static ItemStack plain(Reward reward) {
        return new ItemStack(switch (reward) {
            case ANNEAU_D_OR -> TrinketRegistry.item(Trinket.ANNEAU_D_OR);
            case SINGE_EN_CAGE -> PetRegistry.cage(Species.SINGE);
            case LANTERNE -> TrinketRegistry.item(Trinket.LANTERNE);
            case PISTOLETS -> TrinketRegistry.item(Trinket.PISTOLETS);
            case TRICORNE -> TrinketRegistry.item(Trinket.TRICORNE);
            case EPAULETTE -> TrinketRegistry.item(Trinket.EPAULETTE);
            default -> throw new IllegalArgumentException(reward.id() + " n'est pas un objet");
        });
    }

    /** @param owner qui l'a gagné : son nom reste dessus, même vendu ou volé */
    public static ItemStack stack(int season, Reward reward, String owner) {
        ItemStack stack = plain(reward);
        ListTag lines = new ListTag();
        lines.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal("Saison " + season + " · " + owner)
            .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.WHITE)))));
        stack.getOrCreateTagElement(ItemStack.TAG_DISPLAY).put(ItemStack.TAG_LORE, lines);
        return stack;
    }
}
